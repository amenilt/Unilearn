from typing import Literal

from pydantic import BaseModel, Field


class CourseCandidate(BaseModel):
    id: int
    title: str
    description: str | None = None
    categoryName: str | None = None
    subjectName: str | None = None


class CourseRecommendation(BaseModel):
    course_id: int
    title: str
    subject: str | None
    category: str | None
    score: float = Field(ge=0, le=1)
    matched_terms: list[str]
    explanation: str


class CourseReviewRecommendation(BaseModel):
    course_id: int
    title: str
    average_score_percent: float = Field(ge=0, le=100)
    latest_score_percent: float = Field(ge=0, le=100)
    attempt_count: int = Field(ge=0)
    weak_topics: list[str]
    priority: Literal["high", "moderate"]
    explanation: str


class RecommendationResponse(BaseModel):
    items: list[CourseRecommendation]
    review_items: list[CourseReviewRecommendation] = Field(default_factory=list)
    method: str = "transparent_profile_match"

    model_config = {
        "json_schema_extra": {
            "examples": [
                {
                    "items": [
                        {
                            "course_id": 103,
                            "title": "Data Visualization with Python",
                            "subject": "Computer Science",
                            "category": "Data Science",
                            "score": 0.4,
                            "matched_terms": ["Python", "data visualization"],
                            "explanation": "Matches your learning profile: Python, data visualization.",
                        }
                    ],
                    "review_items": [
                        {
                            "course_id": 101,
                            "title": "Introduction to Statistics",
                            "average_score_percent": 58.0,
                            "latest_score_percent": 46.0,
                            "attempt_count": 3,
                            "weak_topics": ["probability", "sampling"],
                            "priority": "moderate",
                            "explanation": "Review probability and sampling; your recent quiz average is 58.0%.",
                        }
                    ],
                    "method": "transparent_profile_match",
                }
            ]
        }
    }
