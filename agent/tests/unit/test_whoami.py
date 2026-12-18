import base64
from collections.abc import Callable
from urllib.parse import parse_qs

import httpx2
from fastapi.testclient import TestClient

from homestock_agent.app import create_app
from tests.unit.keys import SETTINGS, signing_key, token

ME = {"id": "0190-anna", "name": "Anna Adams", "email": "anna@example.com"}
TOKEN_URL = f"{SETTINGS.keycloak_url}/protocol/openid-connect/token"


def keycloak_and_java(
    exchange_status: int = 200, java: Callable[[httpx2.Request], httpx2.Response] | None = None
) -> tuple[httpx2.MockTransport, list[httpx2.Request]]:
    seen: list[httpx2.Request] = []

    def handle(request: httpx2.Request) -> httpx2.Response:
        seen.append(request)
        if str(request.url) == TOKEN_URL:
            if exchange_status != 200:
                return httpx2.Response(exchange_status, json={"error": "access_denied"})
            return httpx2.Response(200, json={"access_token": "token-for-core"})
        if str(request.url) == f"{SETTINGS.core_url}/api/me":
            if java:
                return java(request)
            if request.headers["Authorization"] != "Bearer token-for-core":
                return httpx2.Response(401)
            return httpx2.Response(200, json={**ME, "client": "homestock-agent"})
        return httpx2.Response(404)

    return httpx2.MockTransport(handle), seen


def whoami(transport: httpx2.MockTransport, incoming: str) -> httpx2.Response:
    app = create_app(SETTINGS, signing_key=signing_key, transport=transport)
    with TestClient(app) as client:
        return client.get("/api/agent/whoami", headers={"Authorization": f"Bearer {incoming}"})


def test_returns_what_java_says_about_the_user() -> None:
    transport, _ = keycloak_and_java()

    response = whoami(transport, token())

    assert response.status_code == 200
    assert response.json() == {**ME, "client": "homestock-agent"}


def test_exchanges_the_incoming_token_for_one_meant_for_java() -> None:
    transport, seen = keycloak_and_java()
    incoming = token()

    whoami(transport, incoming)

    exchange = seen[0]
    form = {key: values[0] for key, values in parse_qs(exchange.content.decode()).items()}
    assert form == {
        "grant_type": "urn:ietf:params:oauth:grant-type:token-exchange",
        "subject_token": incoming,
        "subject_token_type": "urn:ietf:params:oauth:token-type:access_token",
        "audience": "homestock-core",
        "scope": "homestock-core-access",
    }
    credentials = base64.b64encode(b"homestock-agent:test-secret").decode()
    assert exchange.headers["Authorization"] == f"Basic {credentials}"


def test_refused_exchange_gives_502_without_the_token() -> None:
    transport, _ = keycloak_and_java(exchange_status=400)
    incoming = token()

    response = whoami(transport, incoming)

    assert response.status_code == 502
    assert incoming not in response.text


def test_java_down_gives_502() -> None:
    def down(request: httpx2.Request) -> httpx2.Response:
        raise httpx2.ConnectError("refused", request=request)

    transport, _ = keycloak_and_java(java=down)

    assert whoami(transport, token()).status_code == 502


def test_java_refusing_gives_502() -> None:
    transport, _ = keycloak_and_java(java=lambda request: httpx2.Response(401))

    assert whoami(transport, token()).status_code == 502
