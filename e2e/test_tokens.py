"""Java and Python accept only tokens meant for them, from callers allowed to call them (ADR 4)."""

import secrets
from collections.abc import Iterator

import pytest
from client import call, claims, exchange, login_token, request_token
from conftest import JAVA, PASSWORD, PYTHON, Keycloak, wait_until_expired

pytestmark = [pytest.mark.docker, pytest.mark.usefixtures("stack")]

ME = f"{JAVA}/api/me"
STREAM = f"{PYTHON}/api/agent/stream-check?count=1&interval=0.1"


@pytest.fixture(scope="module")
def login() -> str:
    return login_token("anna@example.com")


def test_java_accepts_the_token_the_bff_exchanged_for_it(login: str) -> None:
    answer = call(ME, exchange("homestock-bff", login, "homestock-core"))

    assert answer.status == 200
    assert answer.json()["name"] == "Anna Adams"
    assert answer.json()["client"] == "homestock-bff"


def test_java_accepts_the_token_python_exchanged_for_it(login: str) -> None:
    for_python = exchange("homestock-bff", login, "homestock-agent")

    answer = call(ME, exchange("homestock-agent", for_python, "homestock-core"))

    assert answer.status == 200
    assert answer.json()["client"] == "homestock-agent"


def test_python_accepts_the_token_the_bff_exchanged_for_it(login: str) -> None:
    assert call(STREAM, exchange("homestock-bff", login, "homestock-agent")).status == 200


def test_both_refuse_the_login_token(login: str) -> None:
    assert call(ME, login).status == 401
    assert call(STREAM, login).status == 401


def test_each_refuses_a_token_meant_for_the_other(login: str) -> None:
    assert call(ME, exchange("homestock-bff", login, "homestock-agent")).status == 401
    assert call(STREAM, exchange("homestock-bff", login, "homestock-core")).status == 401


@pytest.fixture
def intruder(keycloak: Keycloak) -> Iterator[tuple[str, str]]:
    """Another application in the realm, allowed to ask for tokens meant for our services."""
    secret = secrets.token_urlsafe(24)
    keycloak.call(
        "POST",
        "/clients",
        {
            "clientId": "e2e-intruder",
            "secret": secret,
            "publicClient": False,
            "directAccessGrantsEnabled": True,
            "optionalClientScopes": ["homestock-core-access", "homestock-agent-access"],
        },
    )
    try:
        yield "e2e-intruder", secret
    finally:
        clients = keycloak.call("GET", "/clients?clientId=e2e-intruder")
        assert isinstance(clients, list)
        for client in clients:
            keycloak.call("DELETE", f"/clients/{client['id']}")


def test_both_refuse_a_token_for_them_from_another_application(intruder: tuple[str, str]) -> None:
    def token(scope: str) -> str:
        status, body = request_token(
            *intruder,
            {
                "grant_type": "password",
                "username": "anna@example.com",
                "password": PASSWORD,
                "scope": f"openid {scope}",
            },
        )
        assert status == 200, body
        return str(body["access_token"])

    for_java = token("homestock-core-access")
    for_python = token("homestock-agent-access")
    assert "homestock-core" in claims(for_java)["aud"]
    assert "homestock-agent" in claims(for_python)["aud"]

    assert call(ME, for_java).status == 401
    assert call(STREAM, for_python).status == 401


def test_both_refuse_an_expired_token(short_tokens: int) -> None:
    login = login_token("anna@example.com")
    for_java = exchange("homestock-bff", login, "homestock-core")
    for_python = exchange("homestock-bff", login, "homestock-agent")
    lifetime = claims(for_java)["exp"] - claims(for_java)["iat"]
    assert lifetime <= short_tokens
    assert call(ME, for_java).status == 200

    wait_until_expired(short_tokens)

    assert call(ME, for_java).status == 401
    assert call(STREAM, for_python).status == 401
