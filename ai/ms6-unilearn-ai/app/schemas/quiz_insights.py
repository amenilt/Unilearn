from datetime import datetime

from pydantic import BaseModel, ConfigDict, Field


class QuizCourseInsight(BaseModel):
    course_id: int = Field(gt=0, alias="courseId")
    attempt_count: int = Field(ge=0, alias="attemptCount")
    average_score_percent: float = Field(ge=0, le=100, alias="averageScorePercent")
    latest_score_percent: float = Field(ge=0, le=100, alias="latestScorePercent")
    best_score_percent: float = Field(ge=0, le=100, alias="bestScorePercent")
    weak_topics: list[str] = Field(default_factory=list, alias="weakTopics")
    last_attempt_at: datetime | None = Field(default=None, alias="lastAttemptAt")

    model_config = ConfigDict(populate_by_name=True)
