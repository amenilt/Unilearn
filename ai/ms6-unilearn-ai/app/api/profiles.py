from fastapi import APIRouter, Depends, HTTPException, Response, status

from app.api.openapi_responses import (
    authentication_errors,
    documented_error,
    validation_error,
    with_errors,
)
from app.api.dependencies import get_profile_service
from app.core.config import Settings, get_settings
from app.core.security import UserContext, require_student
from app.schemas.profile import LearningProfileInput, LearningProfileResponse
from app.services.learning_profiles import LearningProfileService

router = APIRouter(prefix="/api/v1/profile", tags=["learning profile"])

@router.get(
    "/me",
    response_model=LearningProfileResponse,
    summary="Get the current student's learning profile",
    description="Returns interests, goals, and preferences for the authenticated student, or the synthetic demo student in demo mode.",
    responses=with_errors(
        authentication_errors(),
        {
            404: documented_error(
                "Learning profile does not exist for the authenticated student",
                "Learning profile not found",
            )
        },
    ),
)
def get_my_profile(
    user: UserContext = Depends(require_student),
    profiles: LearningProfileService = Depends(get_profile_service),
) -> LearningProfileResponse:
    profile = profiles.get(user.subject)
    if profile is None:
        raise HTTPException(status_code=404, detail="Learning profile not found")
    return profile


@router.put(
    "/me",
    response_model=LearningProfileResponse,
    summary="Create or update the current student's learning profile",
    description="Stores up to 30 interests, 20 goals, and 20 learning preferences for the current student.",
    responses=with_errors(
        authentication_errors("Student role required; writes are disabled in demo mode"),
        validation_error("body", "interests"),
        {
            403: documented_error(
                "Student role required; demo mode does not permit profile changes",
                "Profile changes are disabled in demo mode",
            )
        },
    ),
)
def update_my_profile(
    body: LearningProfileInput,
    user: UserContext = Depends(require_student),
    profiles: LearningProfileService = Depends(get_profile_service),
    settings: Settings = Depends(get_settings),
) -> LearningProfileResponse:
    if settings.demo_mode:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Profile changes are disabled in demo mode",
        )
    return profiles.save(user.subject, body)


@router.delete(
    "/me",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Delete the current student's learning profile",
    description="Idempotently removes the current student's saved interests, goals, and preferences.",
    responses=with_errors(
        {
            204: {"description": "Profile deleted; the response has no body."}
        },
        authentication_errors("Student role required; writes are disabled in demo mode"),
        {
            403: documented_error(
                "Student role required; demo mode does not permit profile changes",
                "Profile changes are disabled in demo mode",
            )
        },
    ),
)
def delete_my_profile(
    user: UserContext = Depends(require_student),
    profiles: LearningProfileService = Depends(get_profile_service),
    settings: Settings = Depends(get_settings),
) -> Response:
    if settings.demo_mode:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Profile changes are disabled in demo mode",
        )
    profiles.delete(user.subject)
    return Response(status_code=status.HTTP_204_NO_CONTENT)
