from fastapi import APIRouter, Depends, HTTPException

from app.api.dependencies import get_quiz_insights_client
from app.api.openapi_responses import (
    authentication_errors,
    upstream_error,
    validation_error,
    with_errors,
)
from app.core.config import Settings, get_settings
from app.core.security import UserContext, require_student
from app.schemas.assistant import AssistantAnswer, AssistantQuestion
from app.services.assistant import find_course_material
from app.services.course_content import CourseContentClient, CourseContentUnavailable
from app.services.demo_data import DemoCourseContentClient, DemoQuizInsightsClient
from app.services.llm import OpenAICompatibleChatClient
from app.services.quiz_insights import QuizInsightsClient, QuizInsightsUnavailable
from app.services.service_discovery import create_ms1_service_resolver

router = APIRouter(prefix="/api/v1/assistant", tags=["pedagogical assistant"])


def get_course_content_client(
    settings: Settings = Depends(get_settings),
) -> CourseContentClient:
    if settings.demo_mode:
        return DemoCourseContentClient()
    return CourseContentClient(
        settings.ms1_courses_url,
        timeout=settings.ms1_request_timeout_seconds,
        service_resolver=create_ms1_service_resolver(settings),
    )


def get_chat_client(settings: Settings = Depends(get_settings)) -> OpenAICompatibleChatClient:
    if settings.demo_mode:
        return OpenAICompatibleChatClient(
            base_url=None,
            model=None,
            api_key=None,
            timeout=settings.llm_timeout_seconds,
        )
    return OpenAICompatibleChatClient(
        base_url=settings.llm_base_url,
        model=settings.llm_model,
        api_key=settings.llm_api_key,
        timeout=settings.llm_timeout_seconds,
    )


@router.post(
    "/chat",
    response_model=AssistantAnswer,
    summary="Ask a question about a course",
    description="Combines MS1 lesson content and MS2 quiz results to answer with cited course passages and personalized review guidance.",
    responses=with_errors(
        authentication_errors(),
        validation_error("body", "course_id"),
        upstream_error("MS1 or MS2 unavailable", "Course content or quiz insights are unavailable"),
    ),
)
@router.post(
    "/ask",
    response_model=AssistantAnswer,
    summary="Ask a question about a course (compatibility alias)",
    description="Compatibility alias for /chat. Combines MS1 lesson content and MS2 quiz results.",
    responses=with_errors(
        authentication_errors(),
        validation_error("body", "course_id"),
        upstream_error("MS1 or MS2 unavailable", "Course content or quiz insights are unavailable"),
    ),
)
def ask_about_course(
    body: AssistantQuestion,
    user: UserContext = Depends(require_student),
    content_client: CourseContentClient = Depends(get_course_content_client),
    chat_client: OpenAICompatibleChatClient = Depends(get_chat_client),
    quiz_insights: QuizInsightsClient | DemoQuizInsightsClient = Depends(get_quiz_insights_client),
    settings: Settings = Depends(get_settings),
) -> AssistantAnswer:
    try:
        lessons = content_client.list_lessons(body.course_id, user.access_token)
    except CourseContentUnavailable as error:
        raise HTTPException(status_code=502, detail="Course content is unavailable") from error
    try:
        insights = quiz_insights.list_course_insights(user.access_token, body.course_id)
    except QuizInsightsUnavailable as error:
        raise HTTPException(status_code=502, detail="Quiz insights are unavailable") from error

    course_insight = next(
        (insight for insight in insights if insight.course_id == body.course_id),
        None,
    )
    guidance: list[str] = []
    if course_insight is not None:
        if course_insight.average_score_percent < settings.quiz_review_score_threshold:
            topics = ", ".join(course_insight.weak_topics[:3])
            detail = f" Focus on: {topics}." if topics else " Review the course material before the next quiz."
            guidance.append(
                f"Your official quiz average is {course_insight.average_score_percent:.1f}%.{detail}"
            )
        else:
            guidance.append(
                f"Your official quiz average is {course_insight.average_score_percent:.1f}%; "
                "you are ready to try the next course unit."
            )

    extractive = find_course_material(body.question, lessons)
    extractive = extractive.model_copy(update={"study_guidance": guidance})
    if extractive.abstained:
        return extractive
    answer = chat_client.answer(body.question, body.history, extractive.citations)
    if answer is None:
        return extractive
    return extractive.model_copy(update={"answer": answer, "mode": "grounded_llm"})
