import re

from app.models.learning_profile import LearningProfile
from app.schemas.quiz_insights import QuizCourseInsight
from app.schemas.recommendation import (
    CourseCandidate,
    CourseRecommendation,
    CourseReviewRecommendation,
)


def _normalize(value: str) -> str:
    return " ".join(re.findall(r"\w+", value.casefold(), flags=re.UNICODE))


def recommend_courses(
    profile: LearningProfile,
    courses: list[CourseCandidate],
    limit: int = 10,
) -> list[CourseRecommendation]:
    normalized_terms: list[tuple[str, str]] = []
    seen_terms: set[str] = set()
    for term in [*profile.interests, *profile.goals, *profile.preferences]:
        normalized = _normalize(term)
        if normalized and normalized not in seen_terms:
            normalized_terms.append((term, normalized))
            seen_terms.add(normalized)
    if not normalized_terms:
        return []

    recommendations: list[CourseRecommendation] = []
    for course in courses:
        course_text = _normalize(
            " ".join(filter(None, [course.title, course.description or "", course.categoryName or "", course.subjectName or ""]))
        )
        padded_text = f" {course_text} "
        matched = [
            term for term, normalized in normalized_terms if f" {normalized} " in padded_text
        ]
        if not matched:
            continue
        score = round(len(matched) / len(normalized_terms), 3)
        recommendations.append(
            CourseRecommendation(
                course_id=course.id,
                title=course.title,
                subject=course.subjectName,
                category=course.categoryName,
                score=score,
                matched_terms=matched,
                explanation=f"Matches your learning profile: {', '.join(matched)}.",
            )
        )

    return sorted(recommendations, key=lambda item: (-item.score, item.course_id))[:limit]


def recommend_review_courses(
    courses: list[CourseCandidate],
    enrolled_ids: set[int],
    insights: list[QuizCourseInsight],
    score_threshold: float = 70,
    limit: int = 10,
) -> list[CourseReviewRecommendation]:
    courses_by_id = {course.id: course for course in courses}
    recommendations: list[CourseReviewRecommendation] = []
    for insight in insights:
        course = courses_by_id.get(insight.course_id)
        if course is None or insight.course_id not in enrolled_ids:
            continue
        if insight.average_score_percent >= score_threshold:
            continue
        priority = "high" if insight.average_score_percent < 50 else "moderate"
        topic_summary = ", ".join(insight.weak_topics[:3])
        explanation = (
            f"Review {topic_summary}; your recent quiz average is "
            f"{insight.average_score_percent:.1f}%."
            if topic_summary
            else f"Your recent quiz average is {insight.average_score_percent:.1f}%."
        )
        recommendations.append(
            CourseReviewRecommendation(
                course_id=course.id,
                title=course.title,
                average_score_percent=insight.average_score_percent,
                latest_score_percent=insight.latest_score_percent,
                attempt_count=insight.attempt_count,
                weak_topics=insight.weak_topics,
                priority=priority,
                explanation=explanation,
            )
        )

    return sorted(
        recommendations,
        key=lambda item: (
            item.priority != "high",
            item.average_score_percent,
            item.course_id,
        ),
    )[:limit]
