import json
from urllib.parse import parse_qs, urlsplit

from app.api.recommendations import get_course_catalog
from app.api.assistant import get_course_content_client
from app.api.assistant import get_chat_client
from app.api.dependencies import get_quiz_insights_client
from app.core.config import Settings, get_settings
from app.core.security import UserContext, get_current_user
from app.schemas.assistant import LessonSource
from app.schemas.quiz_insights import QuizCourseInsight
from app.schemas.recommendation import CourseCandidate
from app.services.course_content import CourseContentClient
from app.services.course_catalog import CourseCatalogClient
from app.services.demo_data import DemoCourseCatalogClient, DemoCourseContentClient


class FakeCatalog:
    def list_published_courses(self, access_token: str) -> list[CourseCandidate]:
        assert access_token == "test-token"
        return [
            CourseCandidate(
                id=1,
                title="Applied Statistics",
                description="Probability and data analysis",
                subjectName="Mathematics",
            ),
            CourseCandidate(id=2, title="Intro to Literature", description="Poetry and prose"),
        ]

    def list_enrolled_course_ids(self, access_token: str) -> set[int]:
        assert access_token == "test-token"
        return set()


class FakeCourseContent:
    def list_lessons(self, course_id: int, access_token: str) -> list[LessonSource]:
        assert course_id == 9
        assert access_token == "test-token"
        return [
            LessonSource(
                chapter_id=2,
                chapter_title="Probability",
                lesson_id=7,
                lesson_title="Events",
                content="Probability measures the likelihood that an event will occur. Events are subsets of a sample space.",
            )
        ]


class FakeChatClient:
    def answer(self, question, history, citations):
        return "Probability measures likelihood. [lesson:7]"


class FakeQuizInsights:
    def list_course_insights(
        self, access_token: str, course_id: int | None = None
    ) -> list[QuizCourseInsight]:
        assert access_token == "test-token"
        insights = [
            QuizCourseInsight(
                course_id=9,
                attempt_count=2,
                average_score_percent=55.0,
                latest_score_percent=50.0,
                best_score_percent=60.0,
                weak_topics=["probability"],
                last_attempt_at="2026-11-20T10:00:00Z",
            )
        ]
        if course_id is not None:
            return [insight for insight in insights if insight.course_id == course_id]
        return insights


def test_profile_can_be_created_and_read_for_authenticated_student(client) -> None:
    response = client.put(
        "/api/v1/profile/me",
        json={
            "interests": [" statistics ", "Statistics", "probability"],
            "goals": ["Data analysis"],
            "preferences": [" short lessons ", "Short lessons", "examples with code"],
        },
    )

    assert response.status_code == 200
    assert response.json()["interests"] == ["statistics", "probability"]
    assert client.get("/api/v1/profile/me").json()["goals"] == ["Data analysis"]
    assert response.json()["preferences"] == ["short lessons", "examples with code"]


def test_profile_rejects_invalid_preferences(client) -> None:
    too_many = [f"preference-{index}" for index in range(21)]
    long_term = "x" * 81

    assert client.put(
        "/api/v1/profile/me",
        json={"preferences": too_many},
    ).status_code == 422
    assert client.put(
        "/api/v1/profile/me",
        json={"preferences": [long_term]},
    ).status_code == 422


def test_profile_can_be_updated_by_its_owner(client) -> None:
    client.put(
        "/api/v1/profile/me",
        json={
            "interests": ["biology"],
            "goals": ["learn genetics"],
            "preferences": ["video"],
        },
    )

    response = client.put(
        "/api/v1/profile/me",
        json={
            "interests": ["chemistry"],
            "goals": ["understand reactions"],
            "preferences": ["text"],
        },
    )

    assert response.status_code == 200
    assert response.json()["interests"] == ["chemistry"]
    assert response.json()["goals"] == ["understand reactions"]
    assert response.json()["preferences"] == ["text"]
    read_back = client.get("/api/v1/profile/me")
    assert read_back.status_code == 200
    assert read_back.json()["interests"] == ["chemistry"]
    assert read_back.json()["goals"] == ["understand reactions"]
    assert read_back.json()["preferences"] == ["text"]


def test_demo_mode_blocks_profile_writes_and_preserves_existing_profile(client) -> None:
    demo_user = UserContext(
        subject="demo-student-001",
        roles=frozenset({"STUDENT"}),
        access_token="",
    )
    client.app.dependency_overrides[get_current_user] = lambda: demo_user
    original = {
        "interests": ["statistics"],
        "goals": ["interpret results"],
        "preferences": ["short lessons"],
    }
    assert client.put("/api/v1/profile/me", json=original).status_code == 200

    demo_settings = Settings(
        environment="development",
        demo_mode=True,
        demo_database_url="sqlite+pysqlite:///:memory:",
    )
    client.app.dependency_overrides[get_settings] = lambda: demo_settings

    update = client.put(
        "/api/v1/profile/me",
        json={
            "interests": ["biology"],
            "goals": ["learn genetics"],
            "preferences": ["video"],
        },
    )
    deletion = client.delete("/api/v1/profile/me")
    read_back = client.get("/api/v1/profile/me")

    assert update.status_code == 403
    assert update.json()["detail"] == "Profile changes are disabled in demo mode"
    assert deletion.status_code == 403
    assert read_back.status_code == 200
    assert read_back.json()["interests"] == original["interests"]
    assert read_back.json()["goals"] == original["goals"]
    assert read_back.json()["preferences"] == original["preferences"]


def test_demo_mode_does_not_configure_external_llm_client() -> None:
    settings = Settings(
        environment="development",
        demo_mode=True,
        demo_database_url="sqlite+pysqlite:///:memory:",
        llm_base_url="https://llm.example.test/v1",
        llm_model="demo-model",
    )

    assert get_chat_client(settings).is_configured is False


def test_demo_mode_uses_only_synthetic_course_services() -> None:
    settings = Settings(
        environment="development",
        demo_mode=True,
        demo_database_url="sqlite+pysqlite:///:memory:",
    )

    assert isinstance(get_course_catalog(settings), DemoCourseCatalogClient)
    assert isinstance(get_course_content_client(settings), DemoCourseContentClient)


def test_course_recommendations_use_profile_and_published_catalog(client) -> None:
    client.put(
        "/api/v1/profile/me",
        json={"interests": ["statistics", "poetry"], "goals": []},
    )
    client.app.dependency_overrides[get_course_catalog] = lambda: FakeCatalog()
    client.app.dependency_overrides[get_quiz_insights_client] = lambda: FakeQuizInsights()

    response = client.get("/api/v1/recommendations/courses")

    assert response.status_code == 200
    items = response.json()["items"]
    assert [item["course_id"] for item in items] == [1, 2]
    assert items[0]["matched_terms"] == ["statistics"]
    assert items[0]["score"] == 0.5


def test_course_recommendations_match_saved_preferences(client) -> None:
    client.put(
        "/api/v1/profile/me",
        json={"preferences": ["probability"]},
    )
    client.app.dependency_overrides[get_course_catalog] = lambda: FakeCatalog()
    client.app.dependency_overrides[get_quiz_insights_client] = lambda: FakeQuizInsights()

    response = client.get("/api/v1/recommendations/courses")

    assert response.status_code == 200
    assert [item["course_id"] for item in response.json()["items"]] == [1]
    assert response.json()["items"][0]["matched_terms"] == ["probability"]


def test_recommendations_require_a_saved_profile(client) -> None:
    client.app.dependency_overrides[get_course_catalog] = lambda: FakeCatalog()

    response = client.get("/api/v1/recommendations/courses")

    assert response.status_code == 404


def test_learning_path_preview_orders_matching_courses(client) -> None:
    client.put("/api/v1/profile/me", json={"interests": ["statistics"], "goals": []})
    client.app.dependency_overrides[get_course_catalog] = lambda: FakeCatalog()

    response = client.get("/api/v1/learning-paths/preview")

    assert response.status_code == 200
    body = response.json()
    assert body["steps"][0]["course_id"] == 1
    assert "prerequisite order is not available" in body["ordering"]


def test_learning_path_is_persisted_and_tracks_step_progress(client) -> None:
    client.put(
        "/api/v1/profile/me",
        json={"interests": ["statistics"], "goals": [], "preferences": []},
    )
    client.app.dependency_overrides[get_course_catalog] = lambda: FakeCatalog()

    created = client.post(
        "/api/v1/learning-paths",
        json={"title": "Statistics foundations", "limit": 5},
    )

    assert created.status_code == 201
    body = created.json()
    assert body["title"] == "Statistics foundations"
    assert body["status"] == "active"
    assert body["prerequisites_available"] is False
    assert body["steps"][0]["course_id"] == 1
    assert body["steps"][0]["objectives"] == ["statistics"]
    assert body["steps"][0]["prerequisite_course_ids"] == []

    path_id = body["id"]
    step_id = body["steps"][0]["id"]
    assert client.get(f"/api/v1/learning-paths/{path_id}").json() == body
    assert len(client.get("/api/v1/learning-paths").json()) == 1

    completed = client.patch(
        f"/api/v1/learning-paths/{path_id}/steps/{step_id}",
        json={"completed": True},
    )
    assert completed.status_code == 200
    assert completed.json()["status"] == "completed"
    assert completed.json()["steps"][0]["completed"] is True
    assert completed.json()["steps"][0]["completed_at"] is not None

    reopened = client.patch(
        f"/api/v1/learning-paths/{path_id}/steps/{step_id}",
        json={"completed": False},
    )
    assert reopened.json()["status"] == "active"
    assert reopened.json()["steps"][0]["completed_at"] is None

    assert client.delete(f"/api/v1/learning-paths/{path_id}").status_code == 204
    assert client.get(f"/api/v1/learning-paths/{path_id}").status_code == 404


def test_learning_path_rejects_nonmatching_courses_and_enforces_ownership(client) -> None:
    client.put(
        "/api/v1/profile/me",
        json={"interests": ["Latin"], "goals": [], "preferences": []},
    )
    client.app.dependency_overrides[get_course_catalog] = lambda: FakeCatalog()

    no_matches = client.post("/api/v1/learning-paths", json={})
    assert no_matches.status_code == 422
    assert client.get("/api/v1/learning-paths").json() == []

    client.put(
        "/api/v1/profile/me",
        json={"interests": ["statistics"], "goals": [], "preferences": []},
    )
    created = client.post("/api/v1/learning-paths", json={})
    path_id = created.json()["id"]
    client.app.dependency_overrides[get_current_user] = lambda: UserContext(
        subject="student-2", roles=frozenset({"STUDENT"}), access_token="other-token"
    )

    assert client.get(f"/api/v1/learning-paths/{path_id}").status_code == 404
    assert client.delete(f"/api/v1/learning-paths/{path_id}").status_code == 404


def test_recommendations_exclude_courses_the_student_is_enrolled_in(client) -> None:
    class EnrolledCatalog(FakeCatalog):
        def list_enrolled_course_ids(self, access_token: str) -> set[int]:
            return {1}

    client.put("/api/v1/profile/me", json={"interests": ["statistics"], "goals": []})
    client.app.dependency_overrides[get_course_catalog] = lambda: EnrolledCatalog()
    client.app.dependency_overrides[get_quiz_insights_client] = lambda: FakeQuizInsights()

    response = client.get("/api/v1/recommendations/courses")

    assert response.status_code == 200
    assert response.json()["items"] == []


def test_profile_is_not_visible_to_another_authenticated_user(client) -> None:
    client.put("/api/v1/profile/me", json={"interests": ["biology"], "goals": []})
    client.app.dependency_overrides[get_current_user] = lambda: UserContext(
        subject="student-2", roles=frozenset({"STUDENT"}), access_token="other-token"
    )

    response = client.get("/api/v1/profile/me")

    assert response.status_code == 404


def test_profile_can_be_deleted_by_its_owner(client) -> None:
    client.put("/api/v1/profile/me", json={"interests": ["biology"], "goals": []})

    response = client.delete("/api/v1/profile/me")

    assert response.status_code == 204
    assert client.get("/api/v1/profile/me").status_code == 404


def test_course_catalog_url_uses_the_configured_ms1_endpoint() -> None:
    client = get_course_catalog(Settings(ms1_courses_url="http://ms1.test/api/courses"))

    assert isinstance(client, CourseCatalogClient)
    assert client.courses_url == "http://ms1.test/api/courses"


def test_recommendations_request_published_ms1_catalog_and_forward_bearer(
    client, monkeypatch
) -> None:
    client.put(
        "/api/v1/profile/me",
        json={"interests": ["statistics"], "goals": []},
    )
    settings = Settings(ms1_courses_url="http://ms1.test/api/courses")
    client.app.dependency_overrides[get_settings] = lambda: settings
    requests = []
    published = {
        "id": 7,
        "title": "Published Statistics",
        "description": "Probability and data analysis",
        "status": "PUBLISHED",
        "subjectName": "Mathematics",
    }
    published_unenrolled = {
        "id": 9,
        "title": "Statistics for Everyone",
        "description": "More statistics and probability",
        "status": "PUBLISHED",
        "subjectName": "Mathematics",
    }
    draft = {
        "id": 8,
        "title": "Draft Statistics",
        "description": "Not visible to students",
        "status": "DRAFT",
        "subjectName": "Mathematics",
    }

    class FakeResponse:
        def __init__(self, payload):
            self.payload = json.dumps(payload).encode()

        def __enter__(self):
            return self

        def __exit__(self, *_args):
            return False

        def read(self):
            return self.payload

    def fake_urlopen(request, timeout):
        requests.append(request)
        parsed = urlsplit(request.full_url)
        if parsed.path == "/api/courses":
            courses = (
                [published, published_unenrolled]
                if parse_qs(parsed.query) == {"status": ["PUBLISHED"]}
                else [published, draft, published_unenrolled]
            )
            return FakeResponse(courses)
        if parsed.path == "/api/enrollments/me":
            return FakeResponse([{"courseId": 7}])
        assert parsed.path == "/api/quizzes/insights/me"
        return FakeResponse([])

    monkeypatch.setattr("app.services.http_json.urlopen", fake_urlopen)
    response = client.get("/api/v1/recommendations/courses")

    assert response.status_code == 200
    assert [item["course_id"] for item in response.json()["items"]] == [9]
    assert len(requests) == 3
    assert all(request.headers["Authorization"] == "Bearer test-token" for request in requests)
    assert parse_qs(urlsplit(requests[0].full_url).query) == {"status": ["PUBLISHED"]}
    assert urlsplit(requests[1].full_url).path == "/api/enrollments/me"
    assert urlsplit(requests[2].full_url).path == "/api/quizzes/insights/me"


def test_assistant_returns_relevant_lesson_excerpt_and_citation(client) -> None:
    client.app.dependency_overrides[get_course_content_client] = lambda: FakeCourseContent()
    client.app.dependency_overrides[get_quiz_insights_client] = lambda: FakeQuizInsights()

    response = client.post(
        "/api/v1/assistant/ask",
        json={"course_id": 9, "question": "What is probability?"},
    )

    assert response.status_code == 200
    body = response.json()
    assert body["abstained"] is False
    assert body["mode"] == "extractive"
    assert body["citations"][0]["lesson_id"] == 7
    assert body["citations"][0]["excerpt"] == "Probability measures the likelihood that an event will occur."
    assert body["study_guidance"] == [
        "Your official quiz average is 55.0%. Focus on: probability."
    ]


def test_assistant_abstains_when_course_has_no_matching_passage(client) -> None:
    client.app.dependency_overrides[get_course_content_client] = lambda: FakeCourseContent()
    client.app.dependency_overrides[get_quiz_insights_client] = lambda: FakeQuizInsights()

    response = client.post(
        "/api/v1/assistant/ask",
        json={"course_id": 9, "question": "Explain quantum mechanics"},
    )

    assert response.status_code == 200
    assert response.json()["abstained"] is True
    assert response.json()["citations"] == []


def test_chat_endpoint_uses_grounded_llm_and_keeps_citations(client) -> None:
    client.app.dependency_overrides[get_course_content_client] = lambda: FakeCourseContent()
    client.app.dependency_overrides[get_quiz_insights_client] = lambda: FakeQuizInsights()
    client.app.dependency_overrides[get_chat_client] = lambda: FakeChatClient()

    response = client.post(
        "/api/v1/assistant/chat",
        json={"course_id": 9, "question": "What is probability?", "history": []},
    )

    assert response.status_code == 200
    assert response.json()["mode"] == "grounded_llm"
    assert response.json()["citations"][0]["lesson_id"] == 7


def test_result_analysis_is_descriptive_and_returns_score_change(client) -> None:
    response = client.post(
        "/api/v1/analysis/results",
        json={
            "results": [
                {
                    "course_id": 4,
                    "course_title": "Statistics",
                    "assessment_id": "quiz-1",
                    "score_percent": 60,
                    "completed_at": "2026-10-01T10:00:00Z",
                },
                {
                    "course_id": 4,
                    "course_title": "Statistics",
                    "assessment_id": "quiz-2",
                    "score_percent": 100,
                    "completed_at": "2026-11-01T10:00:00Z",
                },
            ]
        },
    )

    assert response.status_code == 200
    assert response.json()["average_score"] == 80
    assert response.json()["median_score"] == 80
    assert response.json()["score_change"] == 40
    assert response.json()["courses"][0]["average_score"] == 80


def test_failure_risk_reports_explainable_high_risk_signals(client) -> None:
    response = client.post(
        "/api/v1/analysis/failure-risk",
        json={
            "results": [
                {"course_id": 4, "course_title": "Statistics", "assessment_id": "q1", "score_percent": 60, "completed_at": "2026-10-01T10:00:00Z"},
                {"course_id": 4, "course_title": "Statistics", "assessment_id": "q2", "score_percent": 20, "completed_at": "2026-11-01T10:00:00Z"},
            ],
            "completion_ratio": 0.4,
            "missed_assessments": 2,
        },
    )

    assert response.status_code == 200
    body = response.json()
    assert body["risk_score"] == 100
    assert body["risk_level"] == "high"
    assert {signal["code"] for signal in body["signals"]} == {
        "low_average", "declining_scores", "low_completion", "missed_assessments"
    }


def test_analysis_and_risk_history_persist_with_unverified_provenance(client) -> None:
    results = [
        {
            "course_id": 4,
            "course_title": "Statistics",
            "assessment_id": "quiz-1",
            "score_percent": 60,
            "completed_at": "2026-10-01T10:00:00Z",
        },
        {
            "course_id": 4,
            "course_title": "Statistics",
            "assessment_id": "quiz-2",
            "score_percent": 20,
            "completed_at": "2026-11-01T10:00:00Z",
        },
    ]

    performance = client.post(
        "/api/v1/analysis/results",
        json={"results": results},
    )
    risk = client.post(
        "/api/v1/analysis/failure-risk",
        json={
            "results": results,
            "completion_ratio": 0.4,
            "missed_assessments": 2,
        },
    )

    assert performance.status_code == 200
    assert "does not verify these scores against MS2" in performance.json()["data_note"]
    assert risk.status_code == 200

    performance_history = client.get(
        "/api/v1/analysis/history?analysis_type=performance"
    )
    risk_history = client.get(
        "/api/v1/analysis/history?analysis_type=failure_risk"
    )
    assert len(performance_history.json()) == 1
    assert len(risk_history.json()) == 1

    record = performance_history.json()[0]
    assert record["provenance"] == "student_submitted_unverified"
    assert record["input_data"]["results"][0]["score_percent"] == 60
    assert record["result_data"]["average_score"] == 40
    assert client.get(f"/api/v1/analysis/history/{record['id']}").json() == record

    client.app.dependency_overrides[get_current_user] = lambda: UserContext(
        subject="student-2", roles=frozenset({"STUDENT"}), access_token="other-token"
    )
    assert client.get("/api/v1/analysis/history").json() == []
    assert client.get(f"/api/v1/analysis/history/{record['id']}").status_code == 404
