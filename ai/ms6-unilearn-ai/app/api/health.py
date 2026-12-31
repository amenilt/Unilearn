from fastapi import APIRouter, Request
from fastapi.responses import JSONResponse, Response
from sqlalchemy import text
from sqlalchemy.exc import SQLAlchemyError

from app.core.config import get_settings
from app.db.session import get_engine
from app.schemas.health import (
    HealthResponse,
    ReadinessResponse,
    ReadinessUnavailableResponse,
)

router = APIRouter(tags=["health"])


@router.get(
    "/health",
    response_model=HealthResponse,
    summary="Check that MS6 is running",
    description="Liveness check. Does not require PostgreSQL or Keycloak.",
)
def health() -> HealthResponse:
    return HealthResponse(status="ok")


@router.get(
    "/health/ready",
    response_model=ReadinessResponse,
    responses={
        503: {
            "model": ReadinessUnavailableResponse,
            "description": "Database or configured RabbitMQ broker unavailable",
            "content": {
                "application/json": {
                    "example": {
                        "status": "not_ready",
                        "checks": {
                            "database": "ok",
                            "rabbitmq": "unavailable",
                        },
                    }
                }
            },
        }
    },
    summary="Check MS6 database readiness",
    description="Checks the database and, when configured, the RabbitMQ task broker; returns 503 when a required dependency is unavailable.",
)
def readiness(request: Request) -> ReadinessResponse | Response:
    """Report whether configured service dependencies are available."""
    checks: dict[str, str] = {}
    try:
        with get_engine().connect() as connection:
            connection.execute(text("SELECT 1"))
    except (SQLAlchemyError, ValueError):
        checks["database"] = "unavailable"
    else:
        checks["database"] = "ok"

    settings = get_settings()
    if settings.rabbitmq_host is not None:
        broker = getattr(request.app.state, "async_task_broker", None)
        checks["rabbitmq"] = (
            "ok" if broker is not None and broker.is_connected else "unavailable"
        )

    if "unavailable" in checks.values():
        return JSONResponse(
            status_code=503,
            content={"status": "not_ready", "checks": checks},
        )
    return ReadinessResponse(status="ready", checks=checks)
