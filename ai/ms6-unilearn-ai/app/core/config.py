from functools import lru_cache
from pathlib import Path
from typing import Literal

from pydantic import AnyHttpUrl, Field, SecretStr, field_validator, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict
from sqlalchemy.engine import URL, make_url


def resolve_repository_root(config_file: Path) -> Path:
    """Find the checkout root, or fall back to the copied MS6 service root."""
    resolved_file = config_file.resolve()
    for ancestor in resolved_file.parents:
        if (ancestor / ".git").exists() or (ancestor / "docker-compose.yml").is_file():
            return ancestor

    # The Docker image copies the service into /app, with this file at
    # /app/app/core/config.py. The same package-relative fallback works when
    # running an unpacked service outside a Git checkout.
    app_directory = resolved_file.parent.parent
    return app_directory.parent


def resolve_env_file(repository_root: Path) -> Path | None:
    """Use a local .env only when it exists; containers use injected env vars."""
    env_file = repository_root / ".env"
    return env_file if env_file.is_file() else None


REPOSITORY_ROOT = resolve_repository_root(Path(__file__))
ENV_FILE = resolve_env_file(REPOSITORY_ROOT)


class Settings(BaseSettings):
    app_name: str = "UniLearn AI"
    host: str = "127.0.0.1"
    port: int = Field(default=8086, ge=1, le=65535)
    db_host: str = "localhost"
    db_port: int = Field(default=5433, ge=1, le=65535)
    db_name: str = "unilearn_ms6"
    db_user: str = "unilearn_ms6"
    db_password: SecretStr | None = None
    db_connect_timeout_seconds: int = Field(default=5, ge=1, le=30)
    environment: Literal["development", "test", "staging", "production"] = "production"
    demo_mode: bool = False
    demo_database_url: SecretStr | None = None
    keycloak_issuer_uri: str = "http://localhost:8180/realms/unilearn"
    keycloak_jwk_set_uri: str | None = None
    eureka_server_url: AnyHttpUrl | None = None
    eureka_instance_host: str = "127.0.0.1"
    eureka_instance_port: int | None = Field(default=None, ge=1, le=65535)
    ms1_service_id: str = "MS1-COURSES"
    ms1_discovery_timeout_seconds: float = Field(default=1, gt=0, le=5)
    ms1_courses_url: str = "http://localhost:8081/api/courses"
    ms1_request_timeout_seconds: float = Field(default=5, gt=0, le=30)
    ms2_service_id: str = "MS2-QUIZZES"
    ms2_discovery_timeout_seconds: float = Field(default=1, gt=0, le=5)
    ms2_quizzes_url: str = "http://localhost:8082/api/quizzes"
    ms2_request_timeout_seconds: float = Field(default=5, gt=0, le=30)
    quiz_review_score_threshold: float = Field(default=70, ge=0, le=100)
    rabbitmq_host: str | None = None
    rabbitmq_port: int = Field(default=5672, ge=1, le=65535)
    rabbitmq_user: str = "unilearn"
    rabbitmq_password: SecretStr | None = None
    rabbitmq_virtual_host: str = "/"
    rabbitmq_retry_delay_ms: int = Field(default=1000, ge=1, le=300000)
    rabbitmq_max_attempts: int = Field(default=3, ge=1, le=10)
    llm_base_url: str | None = None
    llm_api_key: SecretStr | None = None
    llm_model: str | None = None
    llm_timeout_seconds: float = Field(default=20, gt=0, le=120)
    risk_low_score_threshold: float = Field(default=50, ge=0, le=100)
    risk_score_decline_threshold: float = Field(default=15, ge=0, le=100)
    risk_completion_threshold: float = Field(default=0.6, ge=0, le=1)
    risk_moderate_score: int = Field(default=30, ge=1, le=100)
    risk_high_score: int = Field(default=60, ge=1, le=100)

    model_config = SettingsConfigDict(
        env_prefix="MS6_",
        case_sensitive=False,
        env_file=ENV_FILE,
        extra="ignore",
    )

    @field_validator("eureka_server_url", mode="before")
    @classmethod
    def empty_eureka_server_url_disables_registration(cls, value: object) -> object:
        return None if value == "" else value

    @field_validator("rabbitmq_host", mode="before")
    @classmethod
    def empty_rabbitmq_host_disables_queue(cls, value: object) -> object:
        return None if value == "" else value

    @model_validator(mode="after")
    def validate_risk_levels(self) -> "Settings":
        if self.risk_high_score <= self.risk_moderate_score:
            raise ValueError("MS6_RISK_HIGH_SCORE must exceed MS6_RISK_MODERATE_SCORE")
        if self.demo_mode and self.environment != "development":
            raise ValueError(
                "MS6_DEMO_MODE=true is allowed only when MS6_ENVIRONMENT=development"
            )
        if self.demo_mode and self.demo_database_url is None:
            raise ValueError("MS6_DEMO_DATABASE_URL is required when MS6_DEMO_MODE=true")
        if self.demo_mode:
            demo_url = make_url(self.demo_database_url.get_secret_value())
            if not demo_url.drivername.startswith("sqlite"):
                raise ValueError("MS6_DEMO_DATABASE_URL must use SQLite")
            if demo_url.database not in (None, "", ":memory:"):
                raise ValueError(
                    "MS6_DEMO_DATABASE_URL must use an in-memory SQLite database"
                )
        if self.rabbitmq_host and (
            self.rabbitmq_password is None
            or not self.rabbitmq_password.get_secret_value()
        ):
            raise ValueError(
                "MS6_RABBITMQ_PASSWORD must be set when MS6_RABBITMQ_HOST is configured"
            )
        return self

    @property
    def jwks_url(self) -> str:
        if self.keycloak_jwk_set_uri:
            return self.keycloak_jwk_set_uri
        return f"{self.keycloak_issuer_uri.rstrip('/')}/protocol/openid-connect/certs"

    @property
    def database_url(self) -> URL:
        if self.demo_mode and self.demo_database_url is not None:
            return make_url(self.demo_database_url.get_secret_value())
        if self.db_password is None or not self.db_password.get_secret_value():
            raise ValueError("MS6_DB_PASSWORD must be set to connect to PostgreSQL")

        return URL.create(
            drivername="postgresql+psycopg",
            username=self.db_user,
            password=self.db_password.get_secret_value(),
            host=self.db_host,
            port=self.db_port,
            database=self.db_name,
        )


@lru_cache
def get_settings() -> Settings:
    return Settings()
