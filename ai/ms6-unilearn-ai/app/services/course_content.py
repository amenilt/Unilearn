from pydantic import ValidationError

from app.schemas.assistant import LessonSource
from app.services.http_json import JsonHttpRequestError, get_json
from app.services.service_discovery import (
    EurekaServiceResolver,
    MS1Endpoint,
    ServiceDiscoveryUnavailable,
)


class CourseContentUnavailable(Exception):
    pass


class CourseContentClient:
    def __init__(
        self,
        courses_url: str,
        timeout: float = 5.0,
        service_resolver: EurekaServiceResolver | None = None,
    ) -> None:
        self.endpoint = MS1Endpoint(courses_url, service_resolver)
        self.timeout = timeout

    def list_lessons(self, course_id: int, access_token: str) -> list[LessonSource]:
        try:
            url = self.endpoint.courses_url(f"/{course_id}/chapters")
        except ServiceDiscoveryUnavailable as error:
            raise CourseContentUnavailable from error
        try:
            chapters = get_json(url, access_token, self.timeout)
        except JsonHttpRequestError as error:
            raise CourseContentUnavailable from error
        if not isinstance(chapters, list):
            raise CourseContentUnavailable

        lessons: list[LessonSource] = []
        try:
            for chapter in chapters:
                for lesson in chapter.get("lessons", []):
                    if lesson.get("content", "").strip():
                        lessons.append(
                            LessonSource(
                                chapter_id=chapter["id"],
                                chapter_title=chapter["title"],
                                lesson_id=lesson["id"],
                                lesson_title=lesson["title"],
                                content=lesson["content"],
                            )
                        )
        except (AttributeError, KeyError, TypeError, ValidationError) as error:
            raise CourseContentUnavailable from error
        return lessons
