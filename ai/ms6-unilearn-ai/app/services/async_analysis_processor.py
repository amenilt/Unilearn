import logging
import re
from datetime import datetime, timezone
from typing import Any

from sqlalchemy.orm import Session, sessionmaker

from app.core.config import Settings
from app.db.session import get_session_factory
from app.models.async_analysis_task import AsyncAnalysisTask
from app.schemas.analysis import (
    FailureRiskRequest,
    PerformanceAnalysisRequest,
)
from app.schemas.async_analysis import AsyncAnalysisTaskMessage
from app.services.analysis import analyze_results, predict_failure_risk

logger = logging.getLogger(__name__)


class InvalidAsyncTask(Exception):
    pass


class AsyncAnalysisProcessor:
    def __init__(
        self,
        settings: Settings,
        session_factory: sessionmaker[Session] | None = None,
    ) -> None:
        self._settings = settings
        self._session_factory = session_factory or get_session_factory()

    def process(self, message: AsyncAnalysisTaskMessage) -> None:
        with self._session_factory() as session:
            task = session.get(AsyncAnalysisTask, message.task_id)
            if task is None:
                raise InvalidAsyncTask("Async task does not exist.")
            if task.subject_id != message.subject_id or task.task_type != message.task_type:
                raise InvalidAsyncTask("Async task message does not match the stored task.")
            if task.status in {"succeeded", "failed"}:
                return

            task.status = "processing"
            task.attempt_count += 1
            task.error_code = None
            task.updated_at = datetime.now(timezone.utc)
            request_data = task.request_data
            task_type = task.task_type
            session.commit()

        try:
            result = self._calculate(task_type, request_data)
        except Exception:
            self._mark_retryable(message.task_id)
            raise

        with self._session_factory() as session:
            task = session.get(AsyncAnalysisTask, message.task_id)
            if task is None:
                raise InvalidAsyncTask("Async task disappeared during processing.")
            if task.status in {"succeeded", "failed"}:
                return
            now = datetime.now(timezone.utc)
            task.status = "succeeded"
            task.result_data = result
            task.error_code = None
            task.updated_at = now
            task.completed_at = now
            session.commit()

    def fail(
        self,
        message: AsyncAnalysisTaskMessage,
        error_code: str,
    ) -> None:
        with self._session_factory() as session:
            task = session.get(AsyncAnalysisTask, message.task_id)
            if task is None:
                raise InvalidAsyncTask("Async task does not exist.")
            if task.subject_id != message.subject_id or task.task_type != message.task_type:
                raise InvalidAsyncTask("Async task message does not match the stored task.")
            if task.status in {"succeeded", "failed"}:
                return
            now = datetime.now(timezone.utc)
            task.status = "failed"
            task.error_code = error_code
            task.updated_at = now
            task.completed_at = now
            session.commit()

    def _mark_retryable(self, task_id: str) -> None:
        with self._session_factory() as session:
            task = session.get(AsyncAnalysisTask, task_id)
            if task is None or task.status in {"succeeded", "failed"}:
                return
            task.status = "queued"
            task.error_code = "processing_error"
            task.updated_at = datetime.now(timezone.utc)
            session.commit()

    def _calculate(
        self,
        task_type: str,
        request_data: dict[str, Any],
    ) -> dict[str, Any]:
        if task_type == "performance":
            request = PerformanceAnalysisRequest.model_validate(request_data)
            return analyze_results(request).model_dump(mode="json")

        if task_type == "failure_risk":
            request = FailureRiskRequest.model_validate(request_data)
            return predict_failure_risk(request, self._settings).model_dump(mode="json")

        if task_type == "comprehensive":
            request = FailureRiskRequest.model_validate(request_data)
            performance_request = PerformanceAnalysisRequest(results=request.results)
            return {
                "performance": analyze_results(performance_request).model_dump(mode="json"),
                "failure_risk": predict_failure_risk(
                    request,
                    self._settings,
                ).model_dump(mode="json"),
            }

        if task_type == "course_progress":
            return self._course_progress(request_data)

        if task_type == "study_plan":
            return self._study_plan(request_data)

        logger.error("Unsupported asynchronous analysis task type: %s", task_type)
        raise InvalidAsyncTask("Unsupported asynchronous analysis task type.")

    def _course_progress(self, request_data: dict[str, Any]) -> dict[str, Any]:
        raw_insights = request_data.get("course_insights")
        if not isinstance(raw_insights, list):
            raise InvalidAsyncTask("Course progress task is missing MS2 quiz insights.")

        threshold = self._settings.quiz_review_score_threshold
        courses: list[dict[str, Any]] = []
        for insight in raw_insights:
            if not isinstance(insight, dict):
                raise InvalidAsyncTask("Course progress task contains an invalid quiz insight.")
            try:
                average = float(insight["average_score_percent"])
                latest = float(insight["latest_score_percent"])
                course_id = int(insight["course_id"])
                attempt_count = int(insight["attempt_count"])
            except (KeyError, TypeError, ValueError) as error:
                raise InvalidAsyncTask("Course progress task contains incomplete quiz insight data.") from error

            weak_topics = insight.get("weak_topics", [])
            if not isinstance(weak_topics, list) or not all(isinstance(topic, str) for topic in weak_topics):
                raise InvalidAsyncTask("Course progress task contains invalid weak-topic data.")
            needs_review = average < threshold
            courses.append(
                {
                    "course_id": course_id,
                    "attempt_count": attempt_count,
                    "average_score_percent": round(average, 1),
                    "latest_score_percent": round(latest, 1),
                    "status": "needs_review" if needs_review else "on_track",
                    "priority": "high" if needs_review and average < 50 else "moderate" if needs_review else "low",
                    "weak_topics": weak_topics[:3],
                    "recommended_action": (
                        "Review the listed weak topics and retry a quiz."
                        if needs_review
                        else "Continue to the next course unit and keep practicing."
                    ),
                }
            )

        overall_average = (
            round(sum(course["average_score_percent"] for course in courses) / len(courses), 1)
            if courses
            else None
        )
        return {
            "course_count": len(courses),
            "needs_review_count": sum(course["status"] == "needs_review" for course in courses),
            "overall_average_score_percent": overall_average,
            "courses": courses,
            "data_source": "MS1 enrolled-course validation and MS2 official quiz attempts",
            "note": (
                "Priorities are study guidance based on official quiz attempts; they are not academic decisions."
            ),
        }

    def _study_plan(self, request_data: dict[str, Any]) -> dict[str, Any]:
        try:
            course_id = int(request_data["course_id"])
            target_score = float(request_data["target_score_percent"])
        except (KeyError, TypeError, ValueError) as error:
            raise InvalidAsyncTask("Study plan task is missing course or target-score data.") from error

        lessons = request_data.get("lessons")
        if not isinstance(lessons, list):
            raise InvalidAsyncTask("Study plan task is missing MS1 lesson content.")
        insight = request_data.get("quiz_insight")
        if insight is not None and not isinstance(insight, dict):
            raise InvalidAsyncTask("Study plan task contains invalid MS2 quiz insight data.")

        weak_topics = insight.get("weak_topics", []) if insight else []
        if not isinstance(weak_topics, list) or not all(isinstance(topic, str) for topic in weak_topics):
            raise InvalidAsyncTask("Study plan task contains invalid weak-topic data.")

        ranked: list[tuple[int, int, dict[str, Any], list[str]]] = []
        for index, lesson in enumerate(lessons):
            if not isinstance(lesson, dict):
                raise InvalidAsyncTask("Study plan task contains invalid lesson data.")
            lesson_text = " ".join(
                str(lesson.get(key, ""))
                for key in ("chapter_title", "lesson_title", "content")
            ).casefold()
            matched = [topic for topic in weak_topics if topic.casefold() in lesson_text]
            topic_tokens = {
                token
                for topic in weak_topics
                for token in re.findall(r"\w+", topic.casefold())
                if len(token) > 2
            }
            lesson_tokens = set(re.findall(r"\w+", lesson_text))
            score = len(topic_tokens.intersection(lesson_tokens)) + (2 * len(matched))
            ranked.append((score, index, lesson, matched))

        if weak_topics:
            ranked.sort(key=lambda item: (-item[0], item[1]))
        selected = ranked[:5]
        steps = []
        for position, (score, _, lesson, matched) in enumerate(selected, start=1):
            reason = (
                f"Revisit weak topic(s): {', '.join(matched)}."
                if matched
                else "Review this foundational lesson before attempting another quiz."
            )
            steps.append(
                {
                    "position": position,
                    "chapter_id": lesson.get("chapter_id"),
                    "chapter_title": lesson.get("chapter_title"),
                    "lesson_id": lesson.get("lesson_id"),
                    "lesson_title": lesson.get("lesson_title"),
                    "reason": reason,
                    "topic_match_score": score,
                }
            )

        average_score = insight.get("average_score_percent") if insight else None
        return {
            "course_id": course_id,
            "target_score_percent": target_score,
            "current_average_score_percent": average_score,
            "weak_topics": weak_topics[:5],
            "steps": steps,
            "data_source": "MS1 course lessons and MS2 official quiz attempts",
            "note": (
                "This plan prioritizes lessons related to quiz weak topics. "
                "It is guidance for study, not a prediction of academic success."
            ),
        }
