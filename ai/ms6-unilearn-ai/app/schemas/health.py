from typing import Literal

from pydantic import BaseModel


class HealthResponse(BaseModel):
    status: str

    model_config = {
        "json_schema_extra": {"examples": [{"status": "ok"}]}
    }


class ReadinessResponse(BaseModel):
    status: Literal["ready"]
    checks: dict[str, str]

    model_config = {
        "json_schema_extra": {
            "examples": [{"status": "ready", "checks": {"database": "ok"}}]
        }
    }


class ReadinessUnavailableResponse(BaseModel):
    status: Literal["not_ready"]
    checks: dict[str, str]

    model_config = {
        "json_schema_extra": {
            "examples": [
                {"status": "not_ready", "checks": {"database": "unavailable"}}
            ]
        }
    }
