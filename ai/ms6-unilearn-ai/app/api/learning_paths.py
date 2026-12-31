from fastapi import APIRouter, Depends, HTTPException, Query, Response, status

from app.api.dependencies import get_path_service, get_profile_service
from app.api.openapi_responses import (
    authentication_errors,
    documented_error,
    profile_not_found_error,
    upstream_error,
    validation_error,
    with_errors,
)
from app.api.recommendations import get_course_catalog
from app.core.security import UserContext, require_student
from app.schemas.errors import APIErrorResponse
from app.schemas.learning_path import (
    LearningPathCreate,
    LearningPathPreview,
    LearningPathResponse,
    LearningPathStep,
    LearningPathStepCompletionUpdate,
)
from app.services.course_catalog import CourseCatalogClient, CourseCatalogUnavailable
from app.services.learning_paths import LearningPathService
from app.services.learning_profiles import LearningProfileService
from app.services.recommendations import recommend_courses

router = APIRouter(prefix="/api/v1/learning-paths", tags=["learning paths"])


@router.get(
    "/preview",
    response_model=LearningPathPreview,
    summary="Preview a personalized course path",
    description="Orders recommended published courses by learning-profile relevance. MS1 does not provide prerequisite data, so this is not prerequisite sequencing.",
    responses=with_errors(
        authentication_errors(),
        profile_not_found_error(),
        validation_error("query", "limit"),
        upstream_error("MS1 catalog unavailable", "Course catalog is unavailable"),
    ),
)
def preview_learning_path(
    limit: int = Query(
        default=10,
        ge=1,
        le=50,
        examples=[5],
        description="Maximum number of matching published courses in the preview (1–50).",
    ),
    user: UserContext = Depends(require_student),
    profiles: LearningProfileService = Depends(get_profile_service),
    catalog: CourseCatalogClient = Depends(get_course_catalog),
) -> LearningPathPreview:
    profile = profiles.get(user.subject)
    if profile is None:
        raise HTTPException(status_code=404, detail="Create a learning profile first")
    try:
        courses = catalog.list_published_courses(user.access_token)
        enrolled_ids = catalog.list_enrolled_course_ids(user.access_token)
    except CourseCatalogUnavailable as error:
        raise HTTPException(status_code=502, detail="Course catalog is unavailable") from error

    recommendations = recommend_courses(
        profile,
        [course for course in courses if course.id not in enrolled_ids],
        limit,
    )
    return LearningPathPreview(
        ordering="profile_relevance; prerequisite order is not available from MS1",
        steps=[
            LearningPathStep(
                step=index,
                course_id=item.course_id,
                title=item.title,
                score=item.score,
                rationale=item.explanation,
            )
            for index, item in enumerate(recommendations, start=1)
        ],
    )


@router.post(
    "",
    response_model=LearningPathResponse,
    status_code=status.HTTP_201_CREATED,
    summary="Generate and save a personalized learning path",
    description=(
        "Persists a path built from the student's saved profile and eligible published MS1 courses. "
        "Step objectives are matched profile terms. Prerequisites are not supplied by MS1, so "
        "the response marks them unavailable instead of inventing dependencies."
    ),
    responses=with_errors(
        authentication_errors(),
        profile_not_found_error(),
        upstream_error("MS1 catalog unavailable", "Course catalog is unavailable"),
        {
            422: {
                "model": APIErrorResponse,
                "description": (
                    "Request validation failed or no eligible courses match the saved profile."
                ),
                "content": {
                    "application/json": {
                        "examples": {
                            "invalid_request": {
                                "summary": "Invalid path request",
                                "value": {
                                    "detail": [
                                        {
                                            "loc": ["body", "limit"],
                                            "msg": "Input does not satisfy the field constraints",
                                            "type": "value_error",
                                            "input": None,
                                        }
                                    ]
                                },
                            },
                            "no_matching_courses": {
                                "summary": "No matching courses",
                                "value": {
                                    "detail": (
                                        "No matching courses are available for this learning path"
                                    )
                                },
                            },
                        }
                    }
                },
            }
        },
    ),
)
def create_learning_path(
    body: LearningPathCreate,
    user: UserContext = Depends(require_student),
    profiles: LearningProfileService = Depends(get_profile_service),
    paths: LearningPathService = Depends(get_path_service),
    catalog: CourseCatalogClient = Depends(get_course_catalog),
) -> LearningPathResponse:
    profile = profiles.get(user.subject)
    if profile is None:
        raise HTTPException(status_code=404, detail="Create a learning profile first")
    try:
        courses = catalog.list_published_courses(user.access_token)
        enrolled_ids = catalog.list_enrolled_course_ids(user.access_token)
    except CourseCatalogUnavailable as error:
        raise HTTPException(status_code=502, detail="Course catalog is unavailable") from error

    recommendations = recommend_courses(
        profile,
        [course for course in courses if course.id not in enrolled_ids],
        body.limit,
    )
    if not recommendations:
        raise HTTPException(
            status_code=422,
            detail="No matching courses are available for this learning path",
        )

    focus = next(iter([*profile.goals, *profile.interests, *profile.preferences]), None)
    title = body.title or (
        f"Learning path: {focus}" if focus else "Personalized learning path"
    )
    return paths.create(user.subject, title, recommendations)


@router.get(
    "",
    response_model=list[LearningPathResponse],
    summary="List the current student's saved learning paths",
    description="Returns only paths owned by the authenticated student, including saved steps and completion status.",
    responses=with_errors(
        {
            200: {
                "description": "Saved learning paths; an empty array means none are saved.",
                "content": {
                    "application/json": {
                        "schema": {
                            "type": "array",
                            "items": {"$ref": "#/components/schemas/LearningPathResponse"},
                            "examples": [[]],
                        }
                    }
                },
            }
        },
        authentication_errors(),
    ),
)
def list_learning_paths(
    user: UserContext = Depends(require_student),
    paths: LearningPathService = Depends(get_path_service),
) -> list[LearningPathResponse]:
    return paths.list(user.subject)


@router.get(
    "/{path_id}",
    response_model=LearningPathResponse,
    summary="Get a saved learning path",
    description="Returns a saved path and its progress only when it belongs to the authenticated student.",
    responses=with_errors(
        authentication_errors(),
        validation_error("path", "path_id"),
        {
            404: documented_error(
                "Path does not exist or is owned by another student",
                "Learning path not found",
            )
        },
    ),
)
def get_learning_path(
    path_id: int,
    user: UserContext = Depends(require_student),
    paths: LearningPathService = Depends(get_path_service),
) -> LearningPathResponse:
    path = paths.get(path_id, user.subject)
    if path is None:
        raise HTTPException(status_code=404, detail="Learning path not found")
    return path


@router.patch(
    "/{path_id}/steps/{step_id}",
    response_model=LearningPathResponse,
    summary="Update completion of a learning-path step",
    description="Marks one owned step complete or incomplete and updates the path completion status.",
    responses=with_errors(
        authentication_errors(),
        validation_error("body", "completed"),
        validation_error("path", "path_id"),
        {
            404: documented_error(
                "Path or step does not exist or is owned by another student",
                "Learning path or step not found",
            )
        },
    ),
)
def update_learning_path_step(
    path_id: int,
    step_id: int,
    body: LearningPathStepCompletionUpdate,
    user: UserContext = Depends(require_student),
    paths: LearningPathService = Depends(get_path_service),
) -> LearningPathResponse:
    path = paths.set_step_completion(
        path_id,
        step_id,
        user.subject,
        body.completed,
    )
    if path is None:
        raise HTTPException(status_code=404, detail="Learning path or step not found")
    return path


@router.delete(
    "/{path_id}",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Delete a saved learning path",
    description="Deletes an owned path and its saved steps.",
    responses=with_errors(
        {204: {"description": "Path deleted; the response has no body."}},
        authentication_errors(),
        validation_error("path", "path_id"),
        {
            404: documented_error(
                "Path does not exist or is owned by another student",
                "Learning path not found",
            )
        },
    ),
)
def delete_learning_path(
    path_id: int,
    user: UserContext = Depends(require_student),
    paths: LearningPathService = Depends(get_path_service),
) -> Response:
    if not paths.delete(path_id, user.subject):
        raise HTTPException(status_code=404, detail="Learning path not found")
    return Response(status_code=status.HTTP_204_NO_CONTENT)
