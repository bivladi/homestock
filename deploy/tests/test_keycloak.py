"""The realm lets people sign in and lets our services exchange tokens, and nothing more."""

import json
import time
from urllib.parse import quote
from urllib.request import urlopen

import pytest
from conftest import Stack
from oidc import (
    PASSWORD,
    REALM,
    Browser,
    Tokens,
    audiences,
    callback_parameters,
    claims,
    exchange,
    login_url,
    pkce,
    request_token,
    sign_in,
)

pytestmark = [pytest.mark.docker, pytest.mark.usefixtures("stack")]

DISCOVERY = "/realms/homestock/.well-known/openid-configuration"


@pytest.fixture(scope="module")
def anna(stack: Stack) -> Tokens:
    return sign_in("anna@example.com")


def get_json(url: str) -> dict:
    with urlopen(url, timeout=30) as response:
        return json.load(response)


def test_issuer_is_public_on_both_addresses(stack: Stack) -> None:
    public = get_json(stack.keycloak_url + DISCOVERY)
    internal = json.loads(
        stack.compose(
            "exec", "--no-TTY", "postgres", "wget", "-qO-", "http://keycloak:8080" + DISCOVERY
        ).stdout
    )

    assert public["issuer"] == internal["issuer"] == REALM
    assert public["token_endpoint"].startswith(REALM)
    assert internal["token_endpoint"].startswith("http://keycloak:8080/")


@pytest.mark.parametrize("name", ["Anna", "Ben"])
def test_demo_users_can_sign_in(name: str) -> None:
    email = f"{name.lower()}@example.com"

    identity = claims(sign_in(email).id)

    assert identity["sub"]
    assert identity["iss"] == REALM
    assert identity["email"] == email
    assert identity["email_verified"] is True
    assert identity["name"].startswith(f"{name} ")


def test_login_token_is_not_meant_for_services(anna: Tokens) -> None:
    assert audiences(anna.access).isdisjoint({"homestock-core", "homestock-agent"})


@pytest.mark.parametrize("service", ["homestock-core", "homestock-agent"])
def test_bff_exchanges_token_for_each_service(anna: Tokens, service: str) -> None:
    status, body = exchange("homestock-bff", anna.access, service)

    assert status == 200, body
    token = claims(body["access_token"])
    assert audiences(body["access_token"]) == {service}
    assert token["azp"] == "homestock-bff"
    assert token["iss"] == REALM
    assert token["sub"] == claims(anna.access)["sub"]
    assert token["email"] == "anna@example.com"
    assert 0 < token["exp"] - token["iat"] <= 300


def test_agent_exchanges_token_for_core(anna: Tokens) -> None:
    _, for_agent = exchange("homestock-bff", anna.access, "homestock-agent")

    status, body = exchange("homestock-agent", for_agent["access_token"], "homestock-core")

    assert status == 200, body
    token = claims(body["access_token"])
    assert audiences(body["access_token"]) == {"homestock-core"}
    assert token["azp"] == "homestock-agent"
    assert token["sub"] == claims(anna.access)["sub"]
    assert token["email"] == "anna@example.com"
    assert 0 < token["exp"] - token["iat"] <= 300


def test_agent_cannot_exchange_token_meant_for_core(anna: Tokens) -> None:
    _, for_core = exchange("homestock-bff", anna.access, "homestock-core")

    status, body = exchange("homestock-agent", for_core["access_token"], "homestock-core")

    assert status in (400, 403), body
    assert "access_token" not in body


def test_login_without_pkce_is_refused() -> None:
    parameters = callback_parameters(Browser().open(login_url(challenge=None)))

    assert parameters["error"] == "invalid_request"


def test_password_grant_is_refused() -> None:
    status, body = request_token(
        "homestock-bff",
        {"grant_type": "password", "username": "anna@example.com", "password": PASSWORD},
    )

    assert status in (400, 401)
    assert body["error"] == "unauthorized_client"


def test_registration_sends_verification_email(stack: Stack) -> None:
    email = "new.person@example.com"
    browser = Browser()
    page = browser.open(login_url(pkce()[1], page="registrations"))
    browser.submit(
        page,
        "kc-register-form",
        {
            "email": email,
            "firstName": "New",
            "lastName": "Person",
            "password": PASSWORD,
            "password-confirm": PASSWORD,
        },
    )

    search = f"{stack.mailpit_url}/api/v1/search?query={quote(f'to:{email}')}"
    deadline = time.monotonic() + 10
    while not (messages := get_json(search)["messages"]) and time.monotonic() < deadline:
        time.sleep(0.2)

    assert len(messages) == 1
    text = get_json(f"{stack.mailpit_url}/api/v1/message/{messages[0]['ID']}")["Text"]
    assert f"{REALM}/login-actions/action-token?" in text
