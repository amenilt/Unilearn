from pathlib import Path

import pytest
from pydantic import ValidationError

from app.core.config import Settings, resolve_env_file, resolve_repository_root


def test_repository_root_resolution_finds_local_windows_checkout(monkeypatch) -> None:
    repository = Path.cwd() / "simulated-checkout"
    config_file = repository / "ai" / "ms6-unilearn-ai" / "app" / "core" / "config.py"
    git_marker = repository / ".git"
    env_file = repository / ".env"
    monkeypatch.setattr(Path, "exists", lambda self: self == git_marker)
    monkeypatch.setattr(Path, "is_file", lambda self: self == env_file)

    assert resolve_repository_root(config_file) == repository.resolve()
    assert resolve_env_file(repository) == env_file


def test_repository_root_resolution_falls_back_to_container_app_without_env_file(
    monkeypatch,
) -> None:
    image_root = Path.cwd() / "simulated-container" / "app"
    config_file = image_root / "app" / "core" / "config.py"
    monkeypatch.setattr(Path, "exists", lambda self: False)
    monkeypatch.setattr(Path, "is_file", lambda self: False)
    monkeypatch.setenv("MS6_APP_NAME", "Container-injected settings")

    assert resolve_repository_root(config_file) == image_root.resolve()
    env_file = resolve_env_file(image_root)
    assert env_file is None
    assert Settings(_env_file=env_file).app_name == "Container-injected settings"


def test_settings_are_loaded_from_environment(monkeypatch) -> None:
    monkeypatch.setenv("MS6_APP_NAME", "Test UniLearn AI")
    monkeypatch.setenv("MS6_HOST", "0.0.0.0")
    monkeypatch.setenv("MS6_PORT", "8090")

    settings = Settings()

    assert settings.app_name == "Test UniLearn AI"
    assert settings.host == "0.0.0.0"
    assert settings.port == 8090


def test_rabbitmq_retry_delay_ms_defaults_to_existing_queue_ttl() -> None:
    settings = Settings(_env_file=None)

    assert settings.rabbitmq_retry_delay_ms == 1000


def test_rabbitmq_retry_delay_ms_is_configurable_from_environment(monkeypatch) -> None:
    monkeypatch.setenv("MS6_RABBITMQ_RETRY_DELAY_MS", "2500")

    settings = Settings(_env_file=None)

    assert settings.rabbitmq_retry_delay_ms == 2500


def test_eureka_registration_is_disabled_for_an_empty_url(monkeypatch) -> None:
    monkeypatch.setenv("MS6_EUREKA_SERVER_URL", "")

    settings = Settings(_env_file=None)

    assert settings.eureka_server_url is None


def test_eureka_settings_are_loaded_from_environment(monkeypatch) -> None:
    monkeypatch.setenv("MS6_EUREKA_SERVER_URL", "http://127.0.0.1:8761/eureka/")
    monkeypatch.setenv("MS6_EUREKA_INSTANCE_HOST", "127.0.0.1")
    monkeypatch.setenv("MS6_EUREKA_INSTANCE_PORT", "8086")

    settings = Settings(_env_file=None)

    assert str(settings.eureka_server_url) == "http://127.0.0.1:8761/eureka/"
    assert settings.eureka_instance_host == "127.0.0.1"
    assert settings.eureka_instance_port == 8086


def test_ms1_request_timeout_defaults_to_five_seconds() -> None:
    assert Settings(_env_file=None).ms1_request_timeout_seconds == 5


def test_ms1_request_timeout_is_configurable_from_environment(monkeypatch) -> None:
    monkeypatch.setenv("MS6_MS1_REQUEST_TIMEOUT_SECONDS", "2.5")

    settings = Settings(_env_file=None)

    assert settings.ms1_request_timeout_seconds == 2.5


def test_database_url_uses_psycopg_and_environment(monkeypatch) -> None:
    monkeypatch.setenv("MS6_DB_HOST", "db.example.test")
    monkeypatch.setenv("MS6_DB_PORT", "5433")
    monkeypatch.setenv("MS6_DB_NAME", "ms6_test")
    monkeypatch.setenv("MS6_DB_USER", "ms6_user")
    monkeypatch.setenv("MS6_DB_PASSWORD", "test:password")

    url = Settings().database_url

    assert url.drivername == "postgresql+psycopg"
    assert url.host == "db.example.test"
    assert url.port == 5433
    assert url.database == "ms6_test"
    assert url.username == "ms6_user"
    assert url.password == "test:password"
    assert "test:password" not in url.render_as_string(hide_password=True)


def test_database_url_requires_a_password() -> None:
    settings = Settings(db_password=None)

    try:
        settings.database_url
    except ValueError as error:
        assert str(error) == "MS6_DB_PASSWORD must be set to connect to PostgreSQL"
    else:
        raise AssertionError("A database URL must not be built without a password")


def test_risk_thresholds_require_high_above_moderate() -> None:
    with pytest.raises(ValueError, match="MS6_RISK_HIGH_SCORE"):
        Settings(risk_moderate_score=70, risk_high_score=60)


def test_demo_mode_is_disabled_by_default_in_production(monkeypatch) -> None:
    monkeypatch.delenv("MS6_ENVIRONMENT", raising=False)
    monkeypatch.delenv("MS6_DEMO_MODE", raising=False)
    monkeypatch.delenv("MS6_DEMO_DATABASE_URL", raising=False)

    settings = Settings(_env_file=None)

    assert settings.demo_mode is False
    assert settings.environment == "production"


def test_demo_mode_requires_explicit_development_and_uses_sqlite(monkeypatch) -> None:
    monkeypatch.setenv("MS6_ENVIRONMENT", "development")
    monkeypatch.setenv("MS6_DEMO_MODE", "true")
    monkeypatch.setenv("MS6_DEMO_DATABASE_URL", "sqlite+pysqlite:///:memory:")

    settings = Settings()

    assert settings.demo_mode is True
    assert settings.environment == "development"
    assert settings.database_url.drivername == "sqlite+pysqlite"


def test_demo_mode_is_rejected_outside_development(monkeypatch) -> None:
    monkeypatch.setenv("MS6_ENVIRONMENT", "production")
    monkeypatch.setenv("MS6_DEMO_MODE", "true")
    monkeypatch.setenv("MS6_DEMO_DATABASE_URL", "sqlite+pysqlite:///:memory:")

    with pytest.raises(ValidationError, match="only when MS6_ENVIRONMENT=development"):
        Settings()


def test_demo_mode_rejects_file_backed_sqlite(monkeypatch) -> None:
    monkeypatch.setenv("MS6_ENVIRONMENT", "development")
    monkeypatch.setenv("MS6_DEMO_MODE", "true")
    monkeypatch.setenv("MS6_DEMO_DATABASE_URL", "sqlite+pysqlite:///student-data.db")

    with pytest.raises(ValidationError, match="in-memory SQLite database"):
        Settings()
