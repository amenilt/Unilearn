import json
from urllib.error import URLError
from urllib.parse import urlsplit

import pytest

from app.api.assistant import get_course_content_client
from app.api.recommendations import get_course_catalog
from app.core.config import Settings, get_settings
from app.services.course_catalog import CourseCatalogClient, CourseCatalogUnavailable
from app.services.course_content import CourseContentClient, CourseContentUnavailable


class FakeResponse:
    def __init__(self, payload) -> None:
        self.payload = json.dumps(payload).encode()

    def __enter__(self):
        return self

    def __exit__(self, *_args):
        return False

    def read(self) -> bytes:
        return self.payload


def test_ms1_clients_receive_the_configured_timeout() -> None:
    settings = Settings(
        _env_file=None,
        ms1_courses_url="http://ms1.test/api/courses",
        ms1_request_timeout_seconds=2.5,
    )

    assert get_course_catalog(settings).timeout == 2.5
    assert get_course_content_client(settings).timeout == 2.5


def test_catalog_rejects_a_malformed_course_response(monkeypatch) -> None:
    monkeypatch.setattr(
        "app.services.course_catalog.get_json",
        lambda *_args, **_kwargs: [{"id": "not-an-integer"}],
    )
    client = CourseCatalogClient("http://ms1.test/api/courses")

    with pytest.raises(CourseCatalogUnavailable):
        client.list_published_courses("student-token")


def test_content_rejects_malformed_nested_course_content(monkeypatch) -> None:
    monkeypatch.setattr(
        "app.services.course_content.get_json",
        lambda *_args, **_kwargs: [{"id": 1, "title": "Chapter", "lessons": [None]}],
    )
    client = CourseContentClient("http://ms1.test/api/courses")

    with pytest.raises(CourseContentUnavailable):
        client.list_lessons(9, "student-token")


def test_assistant_reads_chapters_from_ms1_and_forwards_student_bearer(
    client, monkeypatch
) -> None:
    settings = Settings(ms1_courses_url="http://ms1.test/api/courses")
    client.app.dependency_overrides[get_settings] = lambda: settings
    requests = []

    def fake_urlopen(request, timeout):
        requests.append(request)
        assert timeout == 5.0
        return FakeResponse(
            [
                {
                    "id": 2,
                    "title": "Probability",
                    "lessons": [
                        {
                            "id": 7,
                            "title": "Events",
                            "content": (
                                "Probability measures the likelihood that an event "
                                "will occur. Events are subsets of a sample space."
                            ),
                        },
                        {"id": 8, "title": "Empty lesson", "content": "  "},
                    ],
                }
            ]
        )

    monkeypatch.setattr("app.services.http_json.urlopen", fake_urlopen)

    response = client.post(
        "/api/v1/assistant/ask",
        json={"course_id": 9, "question": "What is probability?"},
    )

    assert response.status_code == 200
    assert response.json()["citations"][0]["lesson_id"] == 7
    assert len(requests) == 1
    assert urlsplit(requests[0].full_url).path == "/api/courses/9/chapters"
    assert requests[0].headers["Authorization"] == "Bearer test-token"
    assert requests[0].headers["Accept"] == "application/json"


def test_assistant_reports_ms1_content_outage_as_bad_gateway(
    client, monkeypatch
) -> None:
    settings = Settings(ms1_courses_url="http://ms1.test/api/courses")
    client.app.dependency_overrides[get_settings] = lambda: settings
    requests = []

    def unavailable(request, timeout):
        requests.append(request)
        raise URLError("MS1 is unavailable")

    monkeypatch.setattr("app.services.http_json.urlopen", unavailable)

    response = client.post(
        "/api/v1/assistant/chat",
        json={"course_id": 9, "question": "What is probability?"},
    )

    assert response.status_code == 502
    assert response.json()["detail"] == "Course content is unavailable"
    assert requests[0].headers["Authorization"] == "Bearer test-token"
