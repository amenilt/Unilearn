import json
from urllib.error import URLError
from urllib.parse import urlsplit

import pytest

from app.services.service_discovery import (
    EurekaServiceResolver,
    MS1Endpoint,
    ServiceDiscoveryUnavailable,
)


class FakeResponse:
    def __init__(self, payload) -> None:
        self.payload = json.dumps(payload).encode()

    def __enter__(self):
        return self

    def __exit__(self, *_args):
        return False

    def read(self) -> bytes:
        return self.payload


def test_resolves_only_up_instances_and_rotates_between_them() -> None:
    requests = []

    def fake_urlopen(request, timeout):
        requests.append((request, timeout))
        return FakeResponse(
            {
                "application": {
                    "instance": [
                        {
                            "status": "DOWN",
                            "hostName": "old-ms1",
                            "port": {"$": 8081, "@enabled": "true"},
                        },
                        {
                            "status": "UP",
                            "hostName": "ms1-a",
                            "port": {"$": 8081, "@enabled": "true"},
                        },
                        {
                            "status": "UP",
                            "ipAddr": "10.0.0.8",
                            "port": {"$": 8082, "@enabled": "true"},
                        },
                    ]
                }
            }
        )

    resolver = EurekaServiceResolver(
        "http://eureka.test/eureka/",
        "MS1-COURSES",
        opener=fake_urlopen,
    )

    assert resolver.resolve_base_url() == "http://ms1-a:8081"
    assert resolver.resolve_base_url() == "http://10.0.0.8:8082"
    assert len(requests) == 2
    assert urlsplit(requests[0][0].full_url).path == "/eureka/apps/MS1-COURSES"
    assert requests[0][0].headers["Accept"] == "application/json"
    assert requests[0][1] == 1.0


@pytest.mark.parametrize(
    "payload",
    [
        {"application": {"instance": []}},
        {"application": {"instance": {"status": "DOWN"}}},
    ],
)
def test_rejects_registry_without_an_up_instance(payload) -> None:
    resolver = EurekaServiceResolver(
        "http://eureka.test/eureka/",
        "MS1-COURSES",
        opener=lambda *_args, **_kwargs: FakeResponse(payload),
    )

    with pytest.raises(ServiceDiscoveryUnavailable):
        resolver.resolve_base_url()


def test_reports_registry_transport_failure() -> None:
    def unavailable(*_args, **_kwargs):
        raise URLError("registry unavailable")

    resolver = EurekaServiceResolver(
        "http://eureka.test/eureka/",
        "MS1-COURSES",
        opener=unavailable,
    )

    with pytest.raises(ServiceDiscoveryUnavailable):
        resolver.resolve_base_url()


def test_ms1_endpoints_use_the_discovered_instance_instead_of_the_fallback_host() -> None:
    class Resolver:
        def resolve_base_url(self) -> str:
            return "http://ms1-discovered:8081"

    endpoint = MS1Endpoint(
        "http://localhost:8081/api/courses",
        service_resolver=Resolver(),
    )

    assert endpoint.courses_url("/42/chapters") == (
        "http://ms1-discovered:8081/api/courses/42/chapters"
    )
    assert endpoint.api_url("/enrollments/me") == (
        "http://ms1-discovered:8081/api/enrollments/me"
    )


@pytest.mark.parametrize(
    ("endpoint_method", "path", "expected_url"),
    [
        (
            "courses_url",
            "/42/chapters",
            "http://ms1-fallback:8081/api/courses/42/chapters",
        ),
        (
            "api_url",
            "/enrollments/me",
            "http://ms1-fallback:8081/api/enrollments/me",
        ),
    ],
)
def test_ms1_endpoints_fall_back_to_configured_url_when_eureka_is_unavailable(
    endpoint_method, path, expected_url
) -> None:
    class UnavailableResolver:
        def resolve_base_url(self) -> str:
            raise ServiceDiscoveryUnavailable

    endpoint = MS1Endpoint(
        "http://ms1-fallback:8081/api/courses",
        service_resolver=UnavailableResolver(),
    )

    assert getattr(endpoint, endpoint_method)(path) == expected_url
