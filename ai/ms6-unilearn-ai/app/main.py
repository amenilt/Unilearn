from contextlib import asynccontextmanager
from copy import deepcopy

import uvicorn
from fastapi import FastAPI
from fastapi.openapi.docs import get_swagger_ui_html

from app.api.health import router as health_router
from app.api.assistant import router as assistant_router
from app.api.analysis import router as analysis_router
from app.api.async_analysis import router as async_analysis_router
from app.api.learning_paths import router as learning_paths_router
from app.api.profiles import router as profile_router
from app.api.recommendations import router as recommendations_router
from app.core.config import get_settings
from app.db.base import Base
from app.db.session import dispose_database_engine, get_engine, get_session_factory
from app.models.learning_profile import LearningProfile
from app.services.demo_data import DEMO_GOALS, DEMO_INTERESTS, DEMO_STUDENT_ID
from app.services.eureka import EurekaRegistration
from app.services.async_analysis_processor import AsyncAnalysisProcessor
from app.services.async_task_broker import AsyncTaskBroker

settings = get_settings()


@asynccontextmanager
async def lifespan(_: FastAPI):
    eureka_registration = EurekaRegistration(settings)
    task_broker = AsyncTaskBroker(settings, AsyncAnalysisProcessor(settings))
    try:
        if settings.demo_mode:
            Base.metadata.create_all(bind=get_engine())
            with get_session_factory()() as session:
                if session.get(LearningProfile, DEMO_STUDENT_ID) is None:
                    session.add(
                        LearningProfile(
                            subject_id=DEMO_STUDENT_ID,
                            interests=DEMO_INTERESTS,
                            goals=DEMO_GOALS,
                        )
                    )
                    session.commit()
        await eureka_registration.start()
        await task_broker.start()
        app.state.async_task_broker = task_broker
        yield
    finally:
        try:
            await task_broker.stop()
        finally:
            try:
                await eureka_registration.stop()
            finally:
                dispose_database_engine()


app = FastAPI(
    title=settings.app_name,
    version="1.0.0",
    description=(
        "UniLearn MS6 provides grounded course assistance, explainable recommendations, "
        "student performance summaries, and advisory risk indicators. In demo mode, all "
        "student and course records are synthetic. Demo mode is disabled by default and "
        "can only be enabled when MS6_ENVIRONMENT=development."
    ),
    openapi_tags=[
        {"name": "health", "description": "Liveness and database readiness."},
        {"name": "learning profile", "description": "Manage the authenticated student's interests, goals, and preferences."},
        {"name": "recommendations", "description": "Rank MS1 published courses against a learning profile."},
        {"name": "pedagogical assistant", "description": "Answer course questions using cited lesson material."},
        {"name": "performance analysis", "description": "Summarize and persist submitted results with explicit unverified provenance; identify advisory risk signals."},
        {"name": "asynchronous analysis", "description": "Queue performance, risk, and combined analyses through RabbitMQ and poll results by task ID."},
        {"name": "learning paths", "description": "Generate, persist, and track personalized learning paths."},
    ],
    lifespan=lifespan,
)
app.include_router(health_router)
app.include_router(assistant_router)
app.include_router(profile_router)
app.include_router(recommendations_router)
app.include_router(analysis_router)
app.include_router(async_analysis_router)
app.include_router(learning_paths_router)


@app.get("/api/v1/openapi.json", include_in_schema=False)
def gateway_openapi_schema() -> dict:
    """Return an OpenAPI view whose paths match the existing Gateway prefix."""
    schema = deepcopy(app.openapi())
    schema["servers"] = [{"url": "/api/ai"}]
    schema["paths"] = {
        (path.removeprefix("/api") if path.startswith("/api/") else path): operations
        for path, operations in schema["paths"].items()
    }
    return schema


@app.get("/api/v1/docs", include_in_schema=False)
def gateway_swagger_docs():
    """Serve Swagger UI through the existing /api/ai/v1 Gateway route."""
    return get_swagger_ui_html(
        openapi_url="./openapi.json",
        title=f"{settings.app_name} - Swagger UI",
    )


if __name__ == "__main__":
    uvicorn.run(app, host=settings.host, port=settings.port)
