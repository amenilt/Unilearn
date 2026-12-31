import asyncio
from unittest.mock import AsyncMock, Mock

import pytest
from fastapi.testclient import TestClient

from app.core.config import Settings
from app.main import app
from app.services.eureka import EurekaRegistration


def test_registration_is_skipped_when_eureka_is_not_configured(monkeypatch) -> None:
    def unexpected_client(**_kwargs):
        raise AssertionError("EurekaClient must not be created when registration is disabled")

    monkeypatch.setattr("app.services.eureka.EurekaClient", unexpected_client)
    registration = EurekaRegistration(Settings(_env_file=None))

    async def run() -> None:
        await registration.start()
        await registration.stop()

    asyncio.run(run())


def test_registration_starts_and_stops_eureka_client(monkeypatch) -> None:
    client = AsyncMock()
    client_factory = Mock(return_value=client)
    monkeypatch.setattr("app.services.eureka.EurekaClient", client_factory)
    registration = EurekaRegistration(
        Settings(
            _env_file=None,
            eureka_server_url="http://127.0.0.1:8761/eureka/",
            eureka_instance_host="127.0.0.1",
            eureka_instance_port=8086,
        )
    )

    async def run() -> None:
        await registration.start()
        await registration.stop()

    asyncio.run(run())

    assert client_factory.call_count == 1
    assert client_factory.call_args.kwargs["app_name"] == "MS6-AI"
    assert (
        client_factory.call_args.kwargs["eureka_server"]
        == "http://127.0.0.1:8761/eureka/"
    )
    assert client_factory.call_args.kwargs["should_discover"] is False
    assert client_factory.call_args.kwargs["instance_host"] == "127.0.0.1"
    assert client_factory.call_args.kwargs["instance_port"] == 8086
    client.start.assert_awaited_once()
    client.stop.assert_awaited_once()


def test_registration_propagates_eureka_startup_failure(monkeypatch) -> None:
    client = AsyncMock()
    client.start.side_effect = ConnectionError("Eureka is unavailable")
    monkeypatch.setattr("app.services.eureka.EurekaClient", lambda **_kwargs: client)
    registration = EurekaRegistration(
        Settings(
            _env_file=None,
            eureka_server_url="http://127.0.0.1:8761/eureka/",
        )
    )

    async def run() -> None:
        with pytest.raises(ConnectionError, match="Eureka is unavailable"):
            await registration.start()

    asyncio.run(run())


def test_application_lifespan_starts_and_stops_eureka_registration(monkeypatch) -> None:
    events = []

    class RegistrationSpy:
        def __init__(self, _settings) -> None:
            pass

        async def start(self) -> None:
            events.append("start")

        async def stop(self) -> None:
            events.append("stop")

    monkeypatch.setattr("app.main.EurekaRegistration", RegistrationSpy)

    with TestClient(app) as client:
        assert client.get("/health").status_code == 200

    assert events == ["start", "stop"]
