from urllib.parse import urlencode

from pydantic import ValidationError

from app.schemas.quiz_insights import QuizCourseInsight
from app.services.http_json import JsonHttpRequestError, get_json
from app.services.service_discovery import (
    EurekaServiceResolver,
    MS2Endpoint,
    ServiceDiscoveryUnavailable,
)


class QuizInsightsUnavailable(Exception):
    pass


class QuizInsightsClient:
    def __init__(
        self,
        quizzes_url: str,
        timeout: float = 5.0,
        service_resolver: EurekaServiceResolver | None = None,
    ) -> None:
        self.endpoint = MS2Endpoint(quizzes_url, service_resolver)
        self.timeout = timeout

    def list_course_insights(
        self,
        access_token: str,
        course_id: int | None = None,
    ) -> list[QuizCourseInsight]:
        try:
            url = self.endpoint.quizzes_url("/insights/me")
        except ServiceDiscoveryUnavailable as error:
            raise QuizInsightsUnavailable from error
        if course_id is not None:
            url = f"{url}?{urlencode({'courseId': course_id})}"
        try:
            payload = get_json(url, access_token, self.timeout)
        except JsonHttpRequestError as error:
            raise QuizInsightsUnavailable from error
        if not isinstance(payload, list):
            raise QuizInsightsUnavailable
        try:
            return [QuizCourseInsight.model_validate(item) for item in payload]
        except (ValidationError, TypeError) as error:
            raise QuizInsightsUnavailable from error
