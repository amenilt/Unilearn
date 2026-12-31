import json
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen


class JsonHttpRequestError(Exception):
    """An upstream GET failed or did not return valid JSON."""


def get_json(url: str, access_token: str, timeout: float) -> object:
    request = Request(
        url,
        headers={
            "Authorization": f"Bearer {access_token}",
            "Accept": "application/json",
        },
        method="GET",
    )
    try:
        with urlopen(request, timeout=timeout) as response:
            return json.load(response)
    except (
        HTTPError,
        URLError,
        TimeoutError,
        OSError,
        UnicodeDecodeError,
        json.JSONDecodeError,
    ) as error:
        raise JsonHttpRequestError("Upstream JSON GET failed") from error
