from copy import deepcopy
from typing import Any

from app.schemas.errors import APIErrorResponse


def documented_error(
    description: str,
    detail: str | list[dict[str, Any]],
) -> dict[str, Any]:
    return {
        "model": APIErrorResponse,
        "description": description,
        "content": {"application/json": {"example": {"detail": detail}}},
    }


def authentication_errors(
    forbidden_description: str = "Student role required",
) -> dict[int, dict[str, Any]]:
    return {
        401: documented_error(
            "Bearer token missing, malformed, expired, or invalid",
            "Bearer token required",
        ),
        403: documented_error(forbidden_description, "Student role required"),
    }


def validation_error(location: str, field: str) -> dict[int, dict[str, Any]]:
    return {
        422: documented_error(
            "Request body or query parameters failed validation",
            [
                {
                    "loc": [location, field],
                    "msg": "Input does not satisfy the field constraints",
                    "type": "value_error",
                    "input": None,
                }
            ],
        )
    }


def profile_not_found_error(
    detail: str = "Create a learning profile first",
) -> dict[int, dict[str, Any]]:
    return {
        404: documented_error(
            "Learning profile does not exist for the authenticated student",
            detail,
        )
    }


def upstream_error(description: str, detail: str) -> dict[int, dict[str, Any]]:
    return {
        502: documented_error(
            description,
            detail,
        )
    }


def with_errors(*groups: dict[int, dict[str, Any]]) -> dict[int, dict[str, Any]]:
    result: dict[int, dict[str, Any]] = {}
    for group in groups:
        for status_code, response in group.items():
            result[status_code] = deepcopy(response)
    return result
