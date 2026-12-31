from pydantic import SecretStr

import app.db.session as db_session
from app.core.config import Settings


def test_postgresql_engine_uses_configured_connection_timeout(monkeypatch) -> None:
    captured = {}
    marker = object()

    def fake_create_engine(url, **kwargs):
        captured["url"] = url
        captured["kwargs"] = kwargs
        return marker

    monkeypatch.setattr(db_session, "create_engine", fake_create_engine)
    settings = Settings(
        db_password=SecretStr("local-test"),
        db_connect_timeout_seconds=3,
    )

    engine = db_session.create_database_engine(settings)

    assert engine is marker
    assert captured["kwargs"]["connect_args"] == {"connect_timeout": 3}


def test_sqlite_engine_does_not_receive_postgresql_timeout(monkeypatch) -> None:
    captured = {}

    def fake_create_engine(url, **kwargs):
        captured["kwargs"] = kwargs
        return object()

    monkeypatch.setattr(db_session, "create_engine", fake_create_engine)
    settings = Settings(
        environment="development",
        demo_mode=True,
        demo_database_url=SecretStr("sqlite+pysqlite:///:memory:"),
    )

    db_session.create_database_engine(settings)

    assert captured["kwargs"]["connect_args"] == {"check_same_thread": False}
