from datetime import datetime
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field


class LearningPathCreate(BaseModel):
    model_config = ConfigDict(
        str_strip_whitespace=True,
        extra="forbid",
        json_schema_extra={
            "examples": [{"title": "Foundations of probability", "limit": 5}]
        },
    )

    title: str | None = Field(default=None, min_length=1, max_length=200)
    limit: int = Field(default=10, ge=1, le=50)


class LearningPathStepCompletionUpdate(BaseModel):
    model_config = ConfigDict(
        extra="forbid",
        json_schema_extra={"examples": [{"completed": True}]},
    )

    completed: bool


class LearningPathStepResponse(BaseModel):
    id: int
    position: int
    course_id: int
    course_title: str
    objectives: list[str]
    prerequisite_course_ids: list[int]
    completed: bool
    completed_at: datetime | None

    model_config = ConfigDict(from_attributes=True)


class LearningPathResponse(BaseModel):
    id: int
    title: str
    status: Literal["active", "completed"]
    prerequisites_available: bool
    created_at: datetime
    updated_at: datetime
    steps: list[LearningPathStepResponse]

    model_config = ConfigDict(
        from_attributes=True,
        json_schema_extra={
            "examples": [
                {
                    "id": 12,
                    "title": "Foundations of probability",
                    "status": "active",
                    "prerequisites_available": False,
                    "created_at": "2026-11-27T10:00:00Z",
                    "updated_at": "2026-11-27T10:00:00Z",
                    "steps": [
                        {
                            "id": 34,
                            "position": 1,
                            "course_id": 103,
                            "course_title": "Introduction to Probability",
                            "objectives": ["probability"],
                            "prerequisite_course_ids": [],
                            "completed": False,
                            "completed_at": None,
                        }
                    ],
                }
            ]
        },
    )


class LearningPathStep(BaseModel):
    step: int
    course_id: int
    title: str
    score: float
    rationale: str


class LearningPathPreview(BaseModel):
    ordering: str
    steps: list[LearningPathStep]

    model_config = {
        "json_schema_extra": {
            "examples": [
                {
                    "ordering": "profile_relevance; prerequisite order is not available from MS1",
                    "steps": [
                        {
                            "step": 1,
                            "course_id": 103,
                            "title": "Data Visualization with Python",
                            "score": 0.4,
                            "rationale": "Matches your learning profile: Python, data visualization.",
                        },
                        {
                            "step": 2,
                            "course_id": 101,
                            "title": "Introduction to Statistics",
                            "score": 0.2,
                            "rationale": "Matches your learning profile: statistics.",
                        },
                    ],
                }
            ]
        }
    }
