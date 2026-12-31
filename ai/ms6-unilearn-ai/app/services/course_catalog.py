from urllib.parse import urlencode

from pydantic import ValidationError

from app.schemas.recommendation import CourseCandidate
from app.services.http_json import JsonHttpRequestError, get_json
from app.services.service_discovery import (
    EurekaServiceResolver,
    MS1Endpoint,
    ServiceDiscoveryUnavailable,
)


class CourseCatalogUnavailable(Exception):
    pass


class CourseCatalogClient:
    def __init__(
        self,
        courses_url: str,
        timeout: float = 5.0,
        service_resolver: EurekaServiceResolver | None = None,
    ) -> None:
        self.courses_url = courses_url
        self.endpoint = MS1Endpoint(courses_url, service_resolver)
        self.timeout = timeout

    def list_published_courses(self, access_token: str) -> list[CourseCandidate]:
        try:
            url = (
                f"{self.endpoint.courses_url()}?"
                f"{urlencode({'status': 'PUBLISHED'})}"
            )
        except ServiceDiscoveryUnavailable as error:
            raise CourseCatalogUnavailable from error
        try:
            payload = get_json(url, access_token, self.timeout)
        except JsonHttpRequestError as error:
            raise CourseCatalogUnavailable from error
        if not isinstance(payload, list):
            raise CourseCatalogUnavailable
        try:
            return [CourseCandidate.model_validate(course) for course in payload]
        except (ValidationError, TypeError) as error:
            raise CourseCatalogUnavailable from error

    def list_enrolled_course_ids(self, access_token: str) -> set[int]:
        try:
            url = self.endpoint.api_url("/enrollments/me")
        except ServiceDiscoveryUnavailable as error:
            raise CourseCatalogUnavailable from error
        try:
            payload = get_json(url, access_token, self.timeout)
        except JsonHttpRequestError as error:
            raise CourseCatalogUnavailable from error
        if not isinstance(payload, list):
            raise CourseCatalogUnavailable
        try:
            return {int(enrollment["courseId"]) for enrollment in payload}
        except (KeyError, TypeError, ValueError) as error:
            raise CourseCatalogUnavailable from error

