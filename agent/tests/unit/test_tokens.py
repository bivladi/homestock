import time
from typing import Any

import pytest
from fastapi.testclient import TestClient

from homestock_agent.app import create_app
from tests.unit.keys import OTHER_KEY, SETTINGS, signing_key, token


@pytest.fixture
def client() -> TestClient:
    return TestClient(create_app(SETTINGS, signing_key=signing_key))


def stream(client: TestClient, token: str | None) -> int:
    headers = {"Authorization": f"Bearer {token}"} if token else {}
    return client.get("/api/agent/stream-check?count=1&interval=0.1", headers=headers).status_code


def test_accepts_token_for_the_agent_from_the_bff(client: TestClient) -> None:
    assert stream(client, token()) == 200


@pytest.mark.parametrize(
    "changes",
    [
        pytest.param({"aud": "homestock-core"}, id="another service"),
        pytest.param({"azp": "homestock-agent"}, id="the agent itself as caller"),
        pytest.param({"azp": "homestock-web"}, id="another caller"),
        pytest.param({"azp": None}, id="no caller"),
        pytest.param({"sub": None}, id="no subject"),
        pytest.param({"iss": "http://localhost:8081/realms/other"}, id="another issuer"),
        pytest.param({"exp": int(time.time()) - 11}, id="expired beyond the tolerance"),
    ],
)
def test_refuses_token(client: TestClient, changes: dict[str, Any]) -> None:
    assert stream(client, token(**changes)) == 401


def test_accepts_token_expired_within_the_tolerance(client: TestClient) -> None:
    assert stream(client, token(exp=int(time.time()) - 5)) == 200


def test_refuses_token_signed_by_another_key(client: TestClient) -> None:
    assert stream(client, token(OTHER_KEY)) == 401


def test_refuses_call_without_token(client: TestClient) -> None:
    response = client.get("/api/agent/stream-check")

    assert response.status_code == 401
    assert response.headers["WWW-Authenticate"] == "Bearer"


def test_refuses_garbage(client: TestClient) -> None:
    assert stream(client, "not-a-token") == 401
