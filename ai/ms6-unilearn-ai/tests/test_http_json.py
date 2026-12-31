import json
from urllib.error import HTTPError, URLError

import pytest

from app.services.http_json import JsonHttpRequestError, get_json


class FakeResponse:
    def __init__(self, body: bytes) -> None:
        self.body = body

    def __enter__(self):
        return self

    def __exit__(self, *_args):
        return False

    def read(self) -> bytes:
        return self.body


def test_get_json_uses_get_bearer_json_accept_and_configured_timeout(monkeypatch) -> None:
    requests = []

    def fake_urlopen(request, timeout):
        requests.append((request, timeout))
        return FakeResponse(json.dumps({"ok": True}).encode())

    monkeypatch.setattr("app.services.http_json.urlopen", fake_urlopen)

    result = get_json("http://ms1.test/api/courses", "student-token", 5.0)

    request, timeout = requests[0]
    assert result == {"ok": True}
    assert request.get_method() == "GET"
    assert request.data is None
    assert request.headers["Authorization"] == "Bearer student-token"
    assert request.headers["Accept"] == "application/json"
    assert timeout == 5.0


@pytest.mark.parametrize(
    "failure",
    [
        URLError("upstream unavailable"),
        TimeoutError("upstream timed out"),
        HTTPError("http://ms1.test/api/courses", 503, "unavailable", None, None),
    ],
)
def test_get_json_normalizes_http_and_transport_failures(monkeypatch, failure) -> None:
    def unavailable(*_args, **_kwargs):
        raise failure

    monkeypatch.setattr("app.services.http_json.urlopen", unavailable)

    with pytest.raises(JsonHttpRequestError) as error:
        get_json("http://ms1.test/api/courses", "student-token", 5.0)

    assert error.value.__cause__ is failure


def test_get_json_normalizes_invalid_json(monkeypatch) -> None:
    monkeypatch.setattr(
        "app.services.http_json.urlopen",
        lambda *_args, **_kwargs: FakeResponse(b"{"),
    )

    with pytest.raises(JsonHttpRequestError):
        get_json("http://ms1.test/api/courses", "student-token", 5.0)
