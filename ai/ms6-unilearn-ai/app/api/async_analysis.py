import asyncio
from typing import Any

from fastapi import APIRouter, Depends, HTTPException, Request, Response, status

from app.api.dependencies import (
    get_async_analysis_task_service,
    get_quiz_insights_client,
)
from app.api.openapi_responses import (
    authentication_errors,
    documented_error,
    upstream_error,
    validation_error,
    with_errors,
)
from app.core.config import Settings, get_settings
from app.core.security import UserContext, require_student
from app.schemas.analysis import FailureRiskRequest, PerformanceAnalysisRequest
from app.schemas.async_analysis import (
    AsyncAnalysisTaskAccepted,
    AsyncAnalysisTaskMessage,
    AsyncAnalysisTaskResponse,
    AsyncAnalysisTaskType,
    CourseProgressTaskRequest,
    StudyPlanTaskRequest,
)
from app.services.async_analysis_tasks import AsyncAnalysisTaskService
from app.services.async_task_broker import AsyncTaskBroker, RabbitMQUnavailable
from app.services.course_catalog import CourseCatalogClient, CourseCatalogUnavailable
from app.services.course_content import CourseContentClient, CourseContentUnavailable
from app.services.demo_data import (
    DemoCourseCatalogClient,
    DemoCourseContentClient,
    DemoQuizInsightsClient,
)
from app.services.quiz_insights import QuizInsightsClient, QuizInsightsUnavailable
from app.services.service_discovery import create_ms1_service_resolver

router = APIRouter(prefix="/api/v1/analysis/tasks", tags=["asynchronous analysis"])


def get_async_course_catalog(
    settings: Settings = Depends(get_settings),
) -> CourseCatalogClient | DemoCourseCatalogClient:
    if settings.demo_mode:
        return DemoCourseCatalogClient()
    return CourseCatalogClient(
        settings.ms1_courses_url,
        timeout=settings.ms1_request_timeout_seconds,
        service_resolver=create_ms1_service_resolver(settings),
    )


def get_async_course_content_client(
    settings: Settings = Depends(get_settings),
) -> CourseContentClient | DemoCourseContentClient:
    if settings.demo_mode:
        return DemoCourseContentClient()
    return CourseContentClient(
        settings.ms1_courses_url,
        timeout=settings.ms1_request_timeout_seconds,
        service_resolver=create_ms1_service_resolver(settings),
    )


def get_async_task_broker(request: Request) -> AsyncTaskBroker:
    broker = getattr(request.app.state, "async_task_broker", None)
    if broker is None:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Asynchronous task queue is unavailable",
        )
    return broker


def _failure_request_data(request: FailureRiskRequest) -> dict[str, Any]:
    return request.model_dump(mode="json")


async def _verify_enrollments(
    request_data: dict[str, Any],
    user: UserContext,
    catalog: CourseCatalogClient | DemoCourseCatalogClient,
) -> None:
    requested_course_ids = {
        int(result["course_id"])
        for result in request_data["results"]
    }
    enrolled_course_ids = await _get_enrolled_course_ids(user, catalog)
    if not requested_course_ids.issubset(enrolled_course_ids):
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Analysis results may only reference courses in which the student is enrolled",
        )


async def _get_enrolled_course_ids(
    user: UserContext,
    catalog: CourseCatalogClient | DemoCourseCatalogClient,
) -> set[int]:
    if isinstance(catalog, DemoCourseCatalogClient):
        return {course.id for course in catalog.list_published_courses(user.access_token)}
    try:
        return await asyncio.to_thread(
            catalog.list_enrolled_course_ids,
            user.access_token,
        )
    except CourseCatalogUnavailable as error:
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail="Could not verify course enrollment with MS1",
        ) from error


async def _get_quiz_insights(
    user: UserContext,
    quiz_insights: QuizInsightsClient | DemoQuizInsightsClient,
    course_id: int | None = None,
):
    try:
        return await asyncio.to_thread(
            quiz_insights.list_course_insights,
            user.access_token,
            course_id,
        )
    except QuizInsightsUnavailable as error:
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail="Could not retrieve quiz insights from MS2",
        ) from error


async def _submit(
    task_type: AsyncAnalysisTaskType,
    request_data: dict[str, Any],
    user: UserContext,
    tasks: AsyncAnalysisTaskService,
    broker: AsyncTaskBroker,
    response: Response,
) -> AsyncAnalysisTaskAccepted:
    task = tasks.create(user.subject, task_type, request_data)
    message = AsyncAnalysisTaskMessage(
        task_id=task.id,
        subject_id=user.subject,
        task_type=task_type,
    )
    try:
        await broker.publish(message)
    except RabbitMQUnavailable as error:
        tasks.mark_publish_failed(task.id)
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Asynchronous task queue is unavailable",
        ) from error

    status_url = f"/api/v1/analysis/tasks/{task.id}"
    response.headers["Location"] = status_url
    return AsyncAnalysisTaskAccepted(
        task_id=task.id,
        status="queued",
        status_url=status_url,
    )


@router.post(
    "/performance",
    status_code=status.HTTP_202_ACCEPTED,
    response_model=AsyncAnalysisTaskAccepted,
    summary="Queue a student performance analysis",
    description="Persists the validated request and queues the existing performance summary calculation for asynchronous processing.",
    responses=with_errors(
        authentication_errors(),
        validation_error("body", "results"),
        upstream_error("MS1 enrollment verification failed", "Could not verify course enrollment with MS1"),
        {
            403: documented_error(
                "At least one result references a course in which the student is not enrolled",
                "Analysis results may only reference enrolled courses",
            ),
            503: documented_error(
                "RabbitMQ is not configured or unavailable",
                "Asynchronous task queue is unavailable",
            )
        },
    ),
)
async def submit_performance_analysis(
    body: PerformanceAnalysisRequest,
    response: Response,
    user: UserContext = Depends(require_student),
    tasks: AsyncAnalysisTaskService = Depends(get_async_analysis_task_service),
    broker: AsyncTaskBroker = Depends(get_async_task_broker),
    catalog: CourseCatalogClient | DemoCourseCatalogClient = Depends(get_async_course_catalog),
) -> AsyncAnalysisTaskAccepted:
    request_data = body.model_dump(mode="json")
    await _verify_enrollments(request_data, user, catalog)
    return await _submit(
        "performance",
        request_data,
        user,
        tasks,
        broker,
        response,
    )


@router.post(
    "/failure-risk",
    status_code=status.HTTP_202_ACCEPTED,
    response_model=AsyncAnalysisTaskAccepted,
    summary="Queue a student failure-risk analysis",
    description="Verifies enrollment with MS1, then persists and queues the heuristic risk calculation for asynchronous processing.",
    responses=with_errors(
        authentication_errors(),
        validation_error("body", "results"),
        upstream_error("MS1 enrollment verification failed", "Could not verify course enrollment with MS1"),
        {
            403: documented_error(
                "At least one result references a course in which the student is not enrolled",
                "Analysis results may only reference enrolled courses",
            ),
            503: documented_error(
                "RabbitMQ is not configured or unavailable",
                "Asynchronous task queue is unavailable",
            )
        },
    ),
)
async def submit_failure_risk_analysis(
    body: FailureRiskRequest,
    response: Response,
    user: UserContext = Depends(require_student),
    tasks: AsyncAnalysisTaskService = Depends(get_async_analysis_task_service),
    broker: AsyncTaskBroker = Depends(get_async_task_broker),
    catalog: CourseCatalogClient | DemoCourseCatalogClient = Depends(get_async_course_catalog),
) -> AsyncAnalysisTaskAccepted:
    request_data = _failure_request_data(body)
    await _verify_enrollments(request_data, user, catalog)
    return await _submit(
        "failure_risk",
        request_data,
        user,
        tasks,
        broker,
        response,
    )


@router.post(
    "/comprehensive",
    status_code=status.HTTP_202_ACCEPTED,
    response_model=AsyncAnalysisTaskAccepted,
    summary="Queue a combined performance and risk analysis",
    description="Verifies enrollment with MS1, then runs the performance summary and risk indicator as one asynchronous analysis.",
    responses=with_errors(
        authentication_errors(),
        validation_error("body", "results"),
        upstream_error("MS1 enrollment verification failed", "Could not verify course enrollment with MS1"),
        {
            403: documented_error(
                "At least one result references a course in which the student is not enrolled",
                "Analysis results may only reference enrolled courses",
            ),
            503: documented_error(
                "RabbitMQ is not configured or unavailable",
                "Asynchronous task queue is unavailable",
            )
        },
    ),
)
async def submit_comprehensive_analysis(
    body: FailureRiskRequest,
    response: Response,
    user: UserContext = Depends(require_student),
    tasks: AsyncAnalysisTaskService = Depends(get_async_analysis_task_service),
    broker: AsyncTaskBroker = Depends(get_async_task_broker),
    catalog: CourseCatalogClient | DemoCourseCatalogClient = Depends(get_async_course_catalog),
) -> AsyncAnalysisTaskAccepted:
    request_data = _failure_request_data(body)
    await _verify_enrollments(request_data, user, catalog)
    return await _submit(
        "comprehensive",
        request_data,
        user,
        tasks,
        broker,
        response,
    )


@router.post(
    "/course-progress",
    status_code=status.HTTP_202_ACCEPTED,
    response_model=AsyncAnalysisTaskAccepted,
    summary="Queue a cross-service course progress review",
    description=(
        "Verifies enrollment in MS1, retrieves the student's official quiz-attempt "
        "aggregates from MS2, and asynchronously prioritizes courses for review."
    ),
    responses=with_errors(
        authentication_errors(),
        validation_error("body", "course_id"),
        upstream_error("MS1 or MS2 unavailable", "Could not retrieve course or quiz data"),
        {
            403: documented_error(
                "The requested course is not part of the student's enrollments",
                "Course enrollment required",
            ),
            503: documented_error(
                "RabbitMQ is not configured or unavailable",
                "Asynchronous task queue is unavailable",
            ),
        },
    ),
)
async def submit_course_progress_review(
    body: CourseProgressTaskRequest,
    response: Response,
    user: UserContext = Depends(require_student),
    tasks: AsyncAnalysisTaskService = Depends(get_async_analysis_task_service),
    broker: AsyncTaskBroker = Depends(get_async_task_broker),
    catalog: CourseCatalogClient | DemoCourseCatalogClient = Depends(get_async_course_catalog),
    quiz_insights: QuizInsightsClient | DemoQuizInsightsClient = Depends(get_quiz_insights_client),
) -> AsyncAnalysisTaskAccepted:
    enrolled_course_ids = await _get_enrolled_course_ids(user, catalog)
    if body.course_id is not None and body.course_id not in enrolled_course_ids:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Course enrollment is required for a course progress review",
        )

    insights = await _get_quiz_insights(user, quiz_insights, body.course_id)
    verified_insights = [
        insight for insight in insights if insight.course_id in enrolled_course_ids
    ]
    request_data = {
        "course_id": body.course_id,
        "enrolled_course_ids": sorted(enrolled_course_ids),
        "course_insights": [
            insight.model_dump(mode="json", by_alias=False)
            for insight in verified_insights
        ],
    }
    return await _submit(
        "course_progress",
        request_data,
        user,
        tasks,
        broker,
        response,
    )


@router.post(
    "/study-plan",
    status_code=status.HTTP_202_ACCEPTED,
    response_model=AsyncAnalysisTaskAccepted,
    summary="Queue a quiz-informed study plan",
    description=(
        "Reads enrolled course lessons from MS1 and quiz weak-topic aggregates from MS2, "
        "then asynchronously builds a focused review sequence."
    ),
    responses=with_errors(
        authentication_errors(),
        validation_error("body", "course_id"),
        upstream_error("MS1 or MS2 unavailable", "Could not retrieve course or quiz data"),
        {
            403: documented_error(
                "The requested course is not part of the student's enrollments",
                "Course enrollment required",
            ),
            503: documented_error(
                "RabbitMQ is not configured or unavailable",
                "Asynchronous task queue is unavailable",
            ),
        },
    ),
)
async def submit_quiz_informed_study_plan(
    body: StudyPlanTaskRequest,
    response: Response,
    user: UserContext = Depends(require_student),
    tasks: AsyncAnalysisTaskService = Depends(get_async_analysis_task_service),
    broker: AsyncTaskBroker = Depends(get_async_task_broker),
    catalog: CourseCatalogClient | DemoCourseCatalogClient = Depends(get_async_course_catalog),
    content: CourseContentClient | DemoCourseContentClient = Depends(get_async_course_content_client),
    quiz_insights: QuizInsightsClient | DemoQuizInsightsClient = Depends(get_quiz_insights_client),
) -> AsyncAnalysisTaskAccepted:
    enrolled_course_ids = await _get_enrolled_course_ids(user, catalog)
    if body.course_id not in enrolled_course_ids:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Course enrollment is required for a study plan",
        )

    try:
        lessons = await asyncio.to_thread(
            content.list_lessons,
            body.course_id,
            user.access_token,
        )
    except CourseContentUnavailable as error:
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail="Could not retrieve lesson content from MS1",
        ) from error

    insights = await _get_quiz_insights(user, quiz_insights, body.course_id)
    course_insight = next(
        (insight for insight in insights if insight.course_id == body.course_id),
        None,
    )
    request_data = {
        "course_id": body.course_id,
        "target_score_percent": body.target_score_percent,
        "lessons": [lesson.model_dump(mode="json") for lesson in lessons],
        "quiz_insight": (
            course_insight.model_dump(mode="json", by_alias=False)
            if course_insight is not None
            else None
        ),
    }
    return await _submit(
        "study_plan",
        request_data,
        user,
        tasks,
        broker,
        response,
    )


@router.get(
    "/{task_id}",
    response_model=AsyncAnalysisTaskResponse,
    summary="Get an asynchronous analysis status",
    description="Returns task status and result only to the student who submitted the task.",
    responses=with_errors(
        authentication_errors(),
        validation_error("path", "task_id"),
        {
            404: documented_error(
                "Task does not exist or is owned by another student",
                "Analysis task not found",
            )
        },
    ),
)
def get_async_analysis_status(
    task_id: str,
    user: UserContext = Depends(require_student),
    tasks: AsyncAnalysisTaskService = Depends(get_async_analysis_task_service),
) -> AsyncAnalysisTaskResponse:
    task = tasks.get_for_subject(task_id, user.subject)
    if task is None:
        raise HTTPException(status_code=404, detail="Analysis task not found")
    return AsyncAnalysisTaskResponse.model_validate(task)
