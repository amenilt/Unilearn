from fastapi import APIRouter, Depends, HTTPException, Query

from app.api.dependencies import get_profile_service, get_quiz_insights_client
from app.api.openapi_responses import (
    authentication_errors,
    profile_not_found_error,
    upstream_error,
    validation_error,
    with_errors,
)
from app.core.config import Settings, get_settings
from app.core.security import UserContext, require_student
from app.schemas.recommendation import RecommendationResponse
from app.services.course_catalog import CourseCatalogClient, CourseCatalogUnavailable
from app.services.demo_data import DemoCourseCatalogClient, DemoQuizInsightsClient
from app.services.learning_profiles import LearningProfileService
from app.services.quiz_insights import QuizInsightsClient, QuizInsightsUnavailable
from app.services.recommendations import recommend_courses, recommend_review_courses
from app.services.service_discovery import create_ms1_service_resolver

router = APIRouter(prefix="/api/v1/recommendations", tags=["recommendations"])


def get_course_catalog(settings: Settings = Depends(get_settings)) -> CourseCatalogClient:
    if settings.demo_mode:
        return DemoCourseCatalogClient()
    return CourseCatalogClient(
        settings.ms1_courses_url,
        timeout=settings.ms1_request_timeout_seconds,
        service_resolver=create_ms1_service_resolver(settings),
    )


@router.get(
    "/courses",
    response_model=RecommendationResponse,
    summary="Recommend published courses",
    description="Combines the MS1 course catalogue and enrollment with MS2 quiz results: it recommends new courses and flags enrolled courses that need review.",
    responses=with_errors(
        authentication_errors(),
        profile_not_found_error(),
        validation_error("query", "limit"),
        upstream_error("MS1 or MS2 unavailable", "Course catalog or quiz insights are unavailable"),
    ),
)
def get_course_recommendations(
    limit: int = Query(
        default=10,
        ge=1,
        le=50,
        examples=[5],
        description="Maximum number of matching published courses to return (1–50).",
    ),
    user: UserContext = Depends(require_student),
    profiles: LearningProfileService = Depends(get_profile_service),
    catalog: CourseCatalogClient = Depends(get_course_catalog),
    quiz_insights: QuizInsightsClient | DemoQuizInsightsClient = Depends(get_quiz_insights_client),
    settings: Settings = Depends(get_settings),
) -> RecommendationResponse:
    profile = profiles.get(user.subject)
    if profile is None:
        raise HTTPException(status_code=404, detail="Create a learning profile first")
    try:
        courses = catalog.list_published_courses(user.access_token)
        enrolled_ids = catalog.list_enrolled_course_ids(user.access_token)
    except CourseCatalogUnavailable as error:
        raise HTTPException(status_code=502, detail="Course catalog is unavailable") from error
    try:
        insights = quiz_insights.list_course_insights(user.access_token)
    except QuizInsightsUnavailable as error:
        raise HTTPException(status_code=502, detail="Quiz insights are unavailable") from error
    review_items = recommend_review_courses(
        courses,
        enrolled_ids,
        insights,
        score_threshold=settings.quiz_review_score_threshold,
        limit=limit,
    )
    courses = [course for course in courses if course.id not in enrolled_ids]
    return RecommendationResponse(
        items=recommend_courses(profile, courses, limit),
        review_items=review_items,
    )
