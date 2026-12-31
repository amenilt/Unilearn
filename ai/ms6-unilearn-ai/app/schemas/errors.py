from typing import Any

from pydantic import BaseModel


class ValidationIssue(BaseModel):
    loc: list[str | int]
    msg: str
    type: str
    input: Any | None = None
    ctx: dict[str, Any] | None = None


class APIErrorResponse(BaseModel):
    detail: str | list[ValidationIssue]

    model_config = {
        "json_schema_extra": {
            "examples": [
                {"detail": "Bearer token required"},
                {
                    "detail": [
                        {
                            "loc": ["body", "course_id"],
                            "msg": "Input should be greater than 0",
                            "type": "greater_than",
                            "input": 0,
                        }
                    ]
                },
            ]
        }
    }
