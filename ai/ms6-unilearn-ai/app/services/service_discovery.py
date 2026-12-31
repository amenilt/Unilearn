import json
from threading import Lock
from urllib.error import HTTPError, URLError
from urllib.parse import quote, urlsplit, urlunsplit
from urllib.request import Request, urlopen

from app.core.config import Settings


class ServiceDiscoveryUnavailable(Exception):
    pass


class EurekaServiceResolver:
    def __init__(
        self,
        eureka_server_url: str,
        service_id: str,
        timeout: float = 1.0,
        opener=None,
    ) -> None:
        self.eureka_server_url = eureka_server_url.rstrip("/")
        self.service_id = service_id.upper()
        self.timeout = timeout
        self._opener = opener or urlopen
        self._selection_lock = Lock()
        self._selection_index = 0

    def resolve_base_url(self) -> str:
        registry_url = f"{self.eureka_server_url}/apps/{quote(self.service_id)}"
        request = Request(registry_url, headers={"Accept": "application/json"})
        try:
            with self._opener(request, timeout=self.timeout) as response:
                registry = json.load(response)
        except (
            HTTPError,
            URLError,
            TimeoutError,
            OSError,
            UnicodeDecodeError,
            json.JSONDecodeError,
        ) as error:
            raise ServiceDiscoveryUnavailable from error

        application = registry.get("application") if isinstance(registry, dict) else None
        instances = application.get("instance") if isinstance(application, dict) else None
        if isinstance(instances, dict):
            instances = [instances]
        if not isinstance(instances, list):
            raise ServiceDiscoveryUnavailable

        available = [
            instance
            for instance in instances
            if isinstance(instance, dict)
            and str(instance.get("status", "")).upper() == "UP"
        ]
        if not available:
            raise ServiceDiscoveryUnavailable

        with self._selection_lock:
            instance = available[self._selection_index % len(available)]
            self._selection_index += 1

        return self._instance_url(instance)

    @staticmethod
    def _instance_url(instance: dict[str, object]) -> str:
        host = instance.get("ipAddr") or instance.get("hostName")
        if not isinstance(host, str) or not host.strip():
            raise ServiceDiscoveryUnavailable

        secure_port = instance.get("securePort")
        secure_enabled = (
            isinstance(secure_port, dict)
            and str(secure_port.get("@enabled", "")).lower() == "true"
        )
        port = secure_port if secure_enabled else instance.get("port")
        if not isinstance(port, dict) or str(port.get("@enabled", "")).lower() == "false":
            raise ServiceDiscoveryUnavailable

        raw_port = port.get("$")
        try:
            port_number = int(raw_port)
        except (TypeError, ValueError) as error:
            raise ServiceDiscoveryUnavailable from error
        if not 1 <= port_number <= 65535:
            raise ServiceDiscoveryUnavailable

        address = f"[{host}]" if ":" in host and not host.startswith("[") else host
        scheme = "https" if secure_enabled else "http"
        return f"{scheme}://{address}:{port_number}"


def create_ms1_service_resolver(settings: Settings) -> EurekaServiceResolver | None:
    if settings.eureka_server_url is None:
        return None
    return EurekaServiceResolver(
        str(settings.eureka_server_url),
        settings.ms1_service_id,
        timeout=settings.ms1_discovery_timeout_seconds,
    )


def create_ms2_service_resolver(settings: Settings) -> EurekaServiceResolver | None:
    if settings.eureka_server_url is None:
        return None
    return EurekaServiceResolver(
        str(settings.eureka_server_url),
        settings.ms2_service_id,
        timeout=settings.ms2_discovery_timeout_seconds,
    )


class MS1Endpoint:
    def __init__(
        self,
        courses_url: str,
        service_resolver: EurekaServiceResolver | None = None,
    ) -> None:
        parsed_url = urlsplit(courses_url)
        if not parsed_url.scheme or not parsed_url.netloc:
            raise ValueError("MS1 courses URL must be absolute")
        self._configured_origin = urlunsplit(
            (parsed_url.scheme, parsed_url.netloc, "", "", "")
        )
        self._courses_path = parsed_url.path.rstrip("/")
        self._service_resolver = service_resolver

    def courses_url(self, suffix: str = "") -> str:
        origin = self._origin()
        return f"{origin.rstrip('/')}{self._courses_path}{suffix}"

    def api_url(self, path: str) -> str:
        api_prefix = self._courses_path.rsplit("/", 1)[0]
        origin = self._origin()
        suffix = path if path.startswith("/") else f"/{path}"
        return f"{origin.rstrip('/')}{api_prefix}{suffix}"

    def _origin(self) -> str:
        if self._service_resolver is None:
            return self._configured_origin
        try:
            return self._service_resolver.resolve_base_url()
        except ServiceDiscoveryUnavailable:
            return self._configured_origin


class MS2Endpoint:
    def __init__(
        self,
        quizzes_url: str,
        service_resolver: EurekaServiceResolver | None = None,
    ) -> None:
        parsed_url = urlsplit(quizzes_url)
        if not parsed_url.scheme or not parsed_url.netloc:
            raise ValueError("MS2 quizzes URL must be absolute")
        self._configured_origin = urlunsplit(
            (parsed_url.scheme, parsed_url.netloc, "", "", "")
        )
        self._quizzes_path = parsed_url.path.rstrip("/")
        self._service_resolver = service_resolver

    def quizzes_url(self, suffix: str = "") -> str:
        origin = self._origin()
        return f"{origin.rstrip('/')}{self._quizzes_path}{suffix}"

    def _origin(self) -> str:
        if self._service_resolver is None:
            return self._configured_origin
        try:
            return self._service_resolver.resolve_base_url()
        except ServiceDiscoveryUnavailable:
            return self._configured_origin
