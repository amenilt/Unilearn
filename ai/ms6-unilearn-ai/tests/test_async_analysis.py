import asyncio
from types import SimpleNamespace

import pytest
from pydantic import SecretStr
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool

from pamqp.commands import Basic

from app.api.async_analysis import get_async_course_catalog
from app.core.config import Settings
from app.core.security import get_current_user
from app.db.base import Base
from app.models.async_analysis_task import AsyncAnalysisTask
from app.schemas.async_analysis import AsyncAnalysisTaskMessage
from app.services.async_analysis_processor import AsyncAnalysisProcessor, InvalidAsyncTask
from app.services.async_task_broker import (
    AsyncTaskBroker,
    RabbitMQUnavailable,
)


PERFORMANCE_RESULTS = [
    {
        "course_id": 101,
        "course_title": "Statistics",
        "assessment_id": "quiz-1",
        "score_percent": 64,
        "completed_at": "2026-10-05T10:00:00Z",
    },
    {
        "course_id": 101,
        "course_title": "Statistics",
        "assessment_id": "quiz-2",
        "score_percent": 82,
        "completed_at": "2026-11-05T10:00:00Z",
    },
]
FAILURE_RISK_REQUEST = {
    "results": PERFORMANCE_RESULTS,
    "completion_ratio": 0.6,
    "missed_assessments": 1,
}


def _database():
    engine = create_engine(
        "sqlite+pysqlite:///:memory:",
        connect_args={"check_same_thread": False},
        poolclass=StaticPool,
    )
    Base.metadata.create_all(engine)
    return engine, sessionmaker(bind=engine, expire_on_commit=False)


def _task(task_type: str, request_data: dict) -> AsyncAnalysisTask:
    return AsyncAnalysisTask(
        id=f"task-{task_type}",
        subject_id="student-1",
        task_type=task_type,
        status="queued",
        request_data=request_data,
        attempt_count=0,
    )


def _message(task: AsyncAnalysisTask) -> AsyncAnalysisTaskMessage:
    return AsyncAnalysisTaskMessage(
        task_id=task.id,
        subject_id=task.subject_id,
        task_type=task.task_type,
    )


@pytest.mark.parametrize(
    ("task_type", "request_data", "expected_keys"),
    [
        ("performance", {"results": PERFORMANCE_RESULTS}, {"average_score"}),
        ("failure_risk", FAILURE_RISK_REQUEST, {"risk_score", "risk_level"}),
        (
            "comprehensive",
            FAILURE_RISK_REQUEST,
            {"performance", "failure_risk"},
        ),
    ],
)
def test_processor_persists_results_and_ignores_duplicate_delivery(
    task_type: str,
    request_data: dict,
    expected_keys: set[str],
) -> None:
    engine, session_factory = _database()
    try:
        task = _task(task_type, request_data)
        with session_factory() as session:
            session.add(task)
            session.commit()

        processor = AsyncAnalysisProcessor(Settings(), session_factory)
        message = _message(task)

        processor.process(message)
        processor.process(message)

        with session_factory() as session:
            stored = session.get(AsyncAnalysisTask, task.id)
            assert stored is not None
            assert stored.status == "succeeded"
            assert stored.attempt_count == 1
            assert expected_keys <= stored.result_data.keys()
            assert stored.completed_at is not None
    finally:
        engine.dispose()


class _FakeIncomingMessage:
    def __init__(self, body: bytes, headers: dict | None = None):
        self.body = body
        self.headers = headers or {}
        self.content_type = "application/json"
        self.message_id = "task-message"
        self.acked = False
        self.nacked = None

    async def ack(self):
        self.acked = True

    async def nack(self, requeue: bool):
        self.nacked = requeue


class _FakeProcessor:
    def __init__(self):
        self.processed = []

    def process(self, message):
        self.processed.append(message.task_id)

    def fail(self, message, error_code):
        self.failed = (message.task_id, error_code)


class _ConfirmedExchange:
    async def publish(self, message, **kwargs):
        self.message = message
        self.kwargs = kwargs
        return Basic.Ack(delivery_tag=1, multiple=False)


class _FakeQueue:
    def __init__(self):
        self.bindings = []

    async def bind(self, *_args, **_kwargs):
        self.bindings.append((_args, _kwargs))

    async def consume(self, _callback):
        return "consumer-tag"

    async def cancel(self, _consumer_tag):
        pass


class _FakeChannel:
    def __init__(self):
        self.is_closed = False
        self.queue_arguments = {}
        self.exchanges = {}
        self.queues = {}

    async def set_qos(self, **_kwargs):
        pass

    async def declare_exchange(self, *_args, **_kwargs):
        exchange = SimpleNamespace(name=_args[0])
        self.exchanges[exchange.name] = exchange
        return exchange

    async def declare_queue(self, name, *, arguments=None, **_kwargs):
        self.queue_arguments[name] = arguments or {}
        queue = _FakeQueue()
        self.queues[name] = queue
        return queue

    async def close(self):
        self.is_closed = True


class _FakeConnection:
    def __init__(self, channel):
        self.is_closed = False
        self._channel = channel

    async def channel(self, **_kwargs):
        return self._channel

    async def close(self):
        self.is_closed = True


@pytest.mark.parametrize("delay_ms", [1000, 2500])
def test_broker_declares_consistent_queues_and_configured_millisecond_ttl(
    monkeypatch,
    delay_ms: int,
) -> None:
    channel = _FakeChannel()
    connection = _FakeConnection(channel)

    async def connect_robust(**_kwargs):
        return connection

    monkeypatch.setattr(
        "app.services.async_task_broker.aio_pika.connect_robust",
        connect_robust,
    )
    settings = Settings(
        _env_file=None,
        rabbitmq_host="rabbitmq",
        rabbitmq_password=SecretStr("local-test"),
        rabbitmq_retry_delay_ms=delay_ms,
    )
    broker = AsyncTaskBroker(settings, _FakeProcessor())

    asyncio.run(broker.start())
    try:
        assert set(channel.exchanges) == {
            broker.TASK_EXCHANGE,
            broker.RETRY_EXCHANGE,
            broker.DEAD_LETTER_EXCHANGE,
        }
        assert channel.queue_arguments[broker.TASK_QUEUE] == {
            "x-dead-letter-exchange": broker.RETRY_EXCHANGE,
            "x-dead-letter-routing-key": broker.RETRY_ROUTING_KEY,
        }
        assert channel.queue_arguments[broker.RETRY_QUEUE] == {
            "x-message-ttl": settings.rabbitmq_retry_delay_ms,
            "x-dead-letter-exchange": broker.TASK_EXCHANGE,
            "x-dead-letter-routing-key": broker.TASK_ROUTING_KEY,
        }
        assert channel.queue_arguments[broker.DEAD_LETTER_QUEUE] == {}
        assert channel.queues[broker.TASK_QUEUE].bindings == [
            (
                (channel.exchanges[broker.TASK_EXCHANGE],),
                {"routing_key": broker.TASK_ROUTING_KEY},
            )
        ]
        assert channel.queues[broker.RETRY_QUEUE].bindings == [
            (
                (channel.exchanges[broker.RETRY_EXCHANGE],),
                {"routing_key": broker.RETRY_ROUTING_KEY},
            )
        ]
        assert channel.queues[broker.DEAD_LETTER_QUEUE].bindings == [
            (
                (channel.exchanges[broker.DEAD_LETTER_EXCHANGE],),
                {"routing_key": broker.DEAD_LETTER_ROUTING_KEY},
            )
        ]
    finally:
        asyncio.run(broker.stop())


def test_publisher_sends_persistent_json_message_and_requires_confirmation() -> None:
    broker = AsyncTaskBroker(Settings(), _FakeProcessor())
    exchange = _ConfirmedExchange()
    broker._connection = SimpleNamespace(is_closed=False)
    broker._channel = SimpleNamespace(is_closed=False)
    broker._task_exchange = exchange
    task = AsyncAnalysisTaskMessage(
        task_id="task-1",
        subject_id="student-1",
        task_type="performance",
    )

    asyncio.run(broker.publish(task))

    assert exchange.kwargs["routing_key"] == broker.TASK_ROUTING_KEY
    assert exchange.kwargs["mandatory"] is True
    assert exchange.message.message_id == task.task_id
    assert exchange.message.content_type == "application/json"
    assert exchange.message.body == task.model_dump_json(by_alias=True).encode()


def test_publisher_fails_explicitly_when_broker_is_disconnected() -> None:
    broker = AsyncTaskBroker(Settings(), _FakeProcessor())

    with pytest.raises(RabbitMQUnavailable):
        asyncio.run(
            broker.publish(
                AsyncAnalysisTaskMessage(
                    task_id="task-1",
                    subject_id="student-1",
                    task_type="performance",
                )
            )
        )


def test_consumer_acknowledges_valid_message_after_processing() -> None:
    engine, session_factory = _database()
    try:
        task = _task("performance", {"results": PERFORMANCE_RESULTS})
        with session_factory() as session:
            session.add(task)
            session.commit()

        processor = AsyncAnalysisProcessor(Settings(), session_factory)
        broker = AsyncTaskBroker(Settings(), processor)
        incoming = _FakeIncomingMessage(
            _message(task).model_dump_json(by_alias=True).encode()
        )

        asyncio.run(broker._on_message(incoming))

        assert incoming.acked is True
        assert incoming.nacked is None
        with session_factory() as session:
            assert session.get(AsyncAnalysisTask, task.id).status == "succeeded"
    finally:
        engine.dispose()


def test_consumer_nacks_transient_processing_failure_for_retry() -> None:
    broker = AsyncTaskBroker(Settings(), _FakeProcessor())

    class FailedProcessor:
        def process(self, _message):
            raise RuntimeError("temporary failure")

    broker._processor = FailedProcessor()
    incoming = _FakeIncomingMessage(
        AsyncAnalysisTaskMessage(
            task_id="task-1",
            subject_id="student-1",
            task_type="performance",
        )
        .model_dump_json(by_alias=True)
        .encode()
    )

    asyncio.run(broker._on_message(incoming))

    assert incoming.nacked is False
    assert incoming.acked is False


def test_consumer_dead_letters_well_formed_message_without_persisted_task() -> None:
    engine, session_factory = _database()
    try:
        broker = AsyncTaskBroker(
            Settings(),
            AsyncAnalysisProcessor(Settings(), session_factory),
        )
        dead_letter_exchange = _ConfirmedExchange()
        broker._dead_letter_exchange = dead_letter_exchange
        task_message = AsyncAnalysisTaskMessage(
            task_id="missing-task",
            subject_id="student-1",
            task_type="performance",
        )
        incoming = _FakeIncomingMessage(
            task_message.model_dump_json(by_alias=True).encode()
        )

        asyncio.run(broker._on_message(incoming))

        assert incoming.acked is True
        assert incoming.nacked is None
        assert dead_letter_exchange.kwargs["routing_key"] == broker.DEAD_LETTER_ROUTING_KEY
        assert dead_letter_exchange.message.headers == {"failureReason": "invalid_task"}
    finally:
        engine.dispose()


def test_consumer_dead_letters_missing_task_after_retry_limit() -> None:
    class MissingTaskProcessor:
        def fail(self, _message, _error_code):
            raise InvalidAsyncTask("Async task does not exist.")

    broker = AsyncTaskBroker(Settings(), MissingTaskProcessor())
    dead_letter_exchange = _ConfirmedExchange()
    broker._dead_letter_exchange = dead_letter_exchange
    task_message = AsyncAnalysisTaskMessage(
        task_id="missing-task",
        subject_id="student-1",
        task_type="performance",
    )
    incoming = _FakeIncomingMessage(
        task_message.model_dump_json(by_alias=True).encode(),
        headers={
            "x-death": [
                {"queue": broker.TASK_QUEUE, "count": Settings().rabbitmq_max_attempts}
            ]
        },
    )

    asyncio.run(broker._on_message(incoming))

    assert incoming.acked is True
    assert incoming.nacked is None
    assert dead_letter_exchange.kwargs["routing_key"] == broker.DEAD_LETTER_ROUTING_KEY
    assert dead_letter_exchange.message.headers == {"failureReason": "invalid_task"}


class _PublishingBroker:
    is_connected = True

    def __init__(self, fail: bool = False):
        self.messages = []
        self.fail = fail

    async def publish(self, message):
        if self.fail:
            raise RabbitMQUnavailable
        self.messages.append(message)


class _EnrolledCatalog:
    def list_enrolled_course_ids(self, access_token: str) -> set[int]:
        assert access_token == "test-token"
        return {101}


def _use_enrolled_catalog(client) -> None:
    client.app.dependency_overrides[get_async_course_catalog] = lambda: _EnrolledCatalog()


def test_async_api_persists_submission_and_returns_polling_location(client) -> None:
    broker = _PublishingBroker()
    client.app.state.async_task_broker = broker
    _use_enrolled_catalog(client)

    response = client.post(
        "/api/v1/analysis/tasks/comprehensive",
        json=FAILURE_RISK_REQUEST,
    )

    assert response.status_code == 202
    body = response.json()
    assert response.headers["location"] == body["status_url"]
    assert body["status"] == "queued"
    assert len(broker.messages) == 1
    assert broker.messages[0].task_id == body["task_id"]

    status_response = client.get(body["status_url"])
    assert status_response.status_code == 200
    assert status_response.json()["status"] == "queued"
    assert status_response.json()["task_type"] == "comprehensive"


def test_async_api_marks_task_failed_when_publish_is_unavailable(client) -> None:
    client.app.state.async_task_broker = _PublishingBroker(fail=True)
    _use_enrolled_catalog(client)

    response = client.post(
        "/api/v1/analysis/tasks/performance",
        json={"results": PERFORMANCE_RESULTS},
    )

    assert response.status_code == 503
    assert response.json()["detail"] == "Asynchronous task queue is unavailable"


def test_async_api_rejects_empty_results(client) -> None:
    response = client.post(
        "/api/v1/analysis/tasks/performance",
        json={"results": []},
    )

    assert response.status_code == 422


def test_async_task_status_is_private_to_the_submitting_student(client) -> None:
    broker = _PublishingBroker()
    client.app.state.async_task_broker = broker
    _use_enrolled_catalog(client)
    response = client.post(
        "/api/v1/analysis/tasks/performance",
        json={"results": PERFORMANCE_RESULTS},
    )
    task_id = response.json()["task_id"]

    from app.core.security import UserContext

    client.app.dependency_overrides[get_current_user] = lambda: UserContext(
        subject="different-student",
        roles=frozenset({"STUDENT"}),
        access_token="test-token",
    )
    status_response = client.get(f"/api/v1/analysis/tasks/{task_id}")

    assert status_response.status_code == 404


def test_async_task_routes_require_authentication(client) -> None:
    client.app.dependency_overrides.pop(get_current_user)

    response = client.get("/api/v1/analysis/tasks/unknown")

    assert response.status_code == 401


def test_rabbitmq_settings_require_a_nonempty_password() -> None:
    with pytest.raises(ValueError, match="MS6_RABBITMQ_PASSWORD"):
        Settings(rabbitmq_host="rabbitmq", rabbitmq_password=SecretStr(""))


def test_rabbitmq_health_check_reports_disconnection(client, monkeypatch) -> None:
    from app.api import health as health_module

    monkeypatch.setattr(
        health_module,
        "get_settings",
        lambda: Settings(
            rabbitmq_host="rabbitmq",
            rabbitmq_password=SecretStr("local-test"),
        ),
    )
    client.app.state.async_task_broker = SimpleNamespace(is_connected=False)
    monkeypatch.setattr(
        health_module,
        "get_engine",
        lambda: SimpleNamespace(
            connect=lambda: _ContextConnection(),
        ),
    )

    response = client.get("/health/ready")

    assert response.status_code == 503
    assert response.json()["checks"] == {"database": "ok", "rabbitmq": "unavailable"}


class _ContextConnection:
    def __enter__(self):
        return self

    def __exit__(self, *_args):
        return None

    def execute(self, _statement):
        return 1
