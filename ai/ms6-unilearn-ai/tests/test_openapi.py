from fastapi.testclient import TestClient

from app.main import app


def _schema_for(reference: dict, components: dict) -> dict:
    schema = reference
    while "$ref" in schema:
        schema_name = schema["$ref"].rsplit("/", 1)[-1]
        schema = components["schemas"][schema_name]
    return schema


def test_swagger_and_openapi_include_documented_examples() -> None:
    with TestClient(app) as client:
        docs = client.get("/docs")
        openapi_response = client.get("/openapi.json")

    assert docs.status_code == 200
    assert "swagger-ui" in docs.text.lower()
    assert openapi_response.status_code == 200

    openapi = openapi_response.json()
    components = openapi["components"]
    assert "/api/v1/assistant/ask" in openapi["paths"]
    bearer_schemes = [
        scheme
        for scheme in components["securitySchemes"].values()
        if scheme.get("type") == "http" and scheme.get("scheme") == "bearer"
    ]
    assert bearer_schemes, "Swagger must expose bearer authentication for Try it out"

    for path, operations in openapi["paths"].items():
        for method, operation in operations.items():
            if method not in {"get", "post", "put", "delete"}:
                continue
            assert operation.get("summary"), f"Missing summary: {method} {path}"
            assert operation.get("description"), f"Missing description: {method} {path}"
            assert operation.get("tags"), f"Missing tag: {method} {path}"
            if path.startswith("/api/"):
                assert operation.get("security"), f"Missing bearer auth: {method} {path}"
                assert "401" in operation["responses"], f"Missing 401 response: {method} {path}"
                assert "403" in operation["responses"], f"Missing 403 response: {method} {path}"

            request_body = operation.get("requestBody")
            if request_body:
                body_schema = request_body["content"]["application/json"]["schema"]
                assert _schema_for(body_schema, components).get("examples"), (
                    f"Missing request example: {method} {path}"
                )
            if request_body or operation.get("parameters"):
                assert "422" in operation["responses"], (
                    f"Missing validation response: {method} {path}"
                )

            if path in {"/api/v1/assistant/chat", "/api/v1/assistant/ask"}:
                assert "502" in operation["responses"]
            if path in {
                "/api/v1/recommendations/courses",
                "/api/v1/learning-paths/preview",
            }:
                assert {"404", "502"}.issubset(operation["responses"])
            if path == "/api/v1/profile/me" and method == "get":
                assert "404" in operation["responses"]

            for code, error in operation["responses"].items():
                if not code.startswith(("4", "5")):
                    continue
                media = error.get("content", {}).get("application/json", {})
                assert media.get("example") or media.get("examples"), (
                    f"Missing error response example: {method} {path} ({code})"
                )
                assert "schema" in media, f"Missing error schema: {method} {path} ({code})"

            successful = [
                response
                for code, response in operation["responses"].items()
                if code.startswith("2")
            ]
            if method == "delete":
                assert any("no body" in response["description"].lower() for response in successful)
                continue

            response_schema = successful[0]["content"]["application/json"]["schema"]
            assert _schema_for(response_schema, components).get("examples"), (
                f"Missing response example: {method} {path}"
            )

    for path in ("/api/v1/recommendations/courses", "/api/v1/learning-paths/preview"):
        limit = next(
            parameter
            for parameter in openapi["paths"][path]["get"]["parameters"]
            if parameter["name"] == "limit"
        )
        assert limit["schema"].get("examples") or limit["schema"].get("example")

    readiness_error = openapi["paths"]["/health/ready"]["get"]["responses"]["503"]
    error_schema = readiness_error["content"]["application/json"]["schema"]
    assert _schema_for(error_schema, components).get("examples")


def test_gateway_swagger_uses_existing_gateway_prefix_without_changing_direct_docs() -> None:
    with TestClient(app) as client:
        direct_schema = client.get("/openapi.json").json()
        gateway_docs = client.get("/api/v1/docs")
        gateway_schema_response = client.get("/api/v1/openapi.json")

    assert gateway_docs.status_code == 200
    assert "./openapi.json" in gateway_docs.text
    assert gateway_schema_response.status_code == 200

    gateway_schema = gateway_schema_response.json()
    assert gateway_schema["servers"] == [{"url": "/api/ai"}]
    assert "/v1/analysis/tasks/performance" in gateway_schema["paths"]
    assert "/v1/profile/me" in gateway_schema["paths"]
    assert "/health/ready" in gateway_schema["paths"]
    assert "/api/v1/analysis/tasks/performance" not in gateway_schema["paths"]
    assert "/api/v1/analysis/tasks/performance" in direct_schema["paths"]
