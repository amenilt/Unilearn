from datetime import datetime
from typing import Any, Literal

from pydantic import BaseModel, ConfigDict, Field

AsyncAnalysisTaskType = Literal[
    "performance",
    "failure_risk",
    "comprehensive",
    "course_progress",
    "study_plan",
]
AsyncAnalysisTaskStatus = Literal["queued", "processing", "succeeded", "failed"]


class AsyncAnalysisTaskMessage(BaseModel):
    schema_version: Literal[1] = Field(default=1, alias="schemaVersion")
    task_id: str = Field(alias="taskId")
    subject_id: str = Field(alias="subjectId")
    task_type: AsyncAnalysisTaskType = Field(alias="taskType")

    model_config = ConfigDict(populate_by_name=True)


class CourseProgressTaskRequest(BaseModel):
    course_id: int | None = Field(default=None, gt=0, alias="courseId")

    model_config = ConfigDict(
        populate_by_name=True,
        json_schema_extra={
            "examples": [{}, {"courseId": 101}],
        },
    )


class StudyPlanTaskRequest(BaseModel):
    course_id: int = Field(gt=0, alias="courseId")
    target_score_percent: float = Field(default=80, gt=0, le=100, alias="targetScorePercent")

    model_config = ConfigDict(
        populate_by_name=True,
        json_schema_extra={
            "examples": [{"courseId": 101, "targetScorePercent": 80}],
        },
    )


class AsyncAnalysisTaskAccepted(BaseModel):
    task_id: str
    status: Literal["queued"]
    status_url: str

    model_config = ConfigDict(
        json_schema_extra={
            "examples": [
                {
                    "task_id": "8aa5a0cb-eab1-41c5-9296-12e0fb55c178",
                    "status": "queued",
                    "status_url": "/api/v1/analysis/tasks/8aa5a0cb-eab1-41c5-9296-12e0fb55c178",
                }
            ]
        }
    )


class AsyncAnalysisTaskResponse(BaseModel):
    task_id: str = Field(validation_alias="id")
    task_type: AsyncAnalysisTaskType
    status: AsyncAnalysisTaskStatus
    result_data: dict[str, Any] | None
    error_code: str | None
    attempt_count: int
    created_at: datetime
    updated_at: datetime
    completed_at: datetime | None

    model_config = ConfigDict(
        from_attributes=True,
        populate_by_name=True,
        json_schema_extra={
            "examples": [
                {
                    "task_id": "8aa5a0cb-eab1-41c5-9296-12e0fb55c178",
                    "task_type": "performance",
                    "status": "succeeded",
                    "result_data": {"average_score": 82.0},
                    "error_code": None,
                    "attempt_count": 1,
                    "created_at": "2026-11-27T10:00:00Z",
                    "updated_at": "2026-11-27T10:00:01Z",
                    "completed_at": "2026-11-27T10:00:01Z",
                }
            ]
        },
    )
