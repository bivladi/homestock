"""The realm lets people sign in and lets our services exchange tokens, and nothing more."""

import json
import re
import time
from urllib.parse import parse_qs, quote, urlencode, urlsplit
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
    exchange_form,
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


def test_token_requested_internally_has_the_public_issuer(stack: Stack, anna: Tokens) -> None:
    """Our services ask for tokens over the internal address."""
    form = {
        "client_id": "homestock-bff",
        "client_secret": "homestock-bff-local-only",
        **exchange_form(anna.access, "homestock-core"),
    }
    response = stack.compose(
        "exec",
        "--no-TTY",
        "postgres",
        "wget",
        "-qO-",
        f"--post-data={urlencode(form)}",
        "http://keycloak:8080/realms/homestock/protocol/openid-connect/token",
    )

    assert claims(json.loads(response.stdout)["access_token"])["iss"] == REALM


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


def emailed_link(stack: Stack, address: str) -> str:
    search = f"{stack.mailpit_url}/api/v1/search?query={quote(f'to:{address}')}"
    deadline = time.monotonic() + 10
    while not (messages := get_json(search)["messages"]):
        assert time.monotonic() < deadline, "no email arrived"
        time.sleep(0.2)
    assert len(messages) == 1
    text = get_json(f"{stack.mailpit_url}/api/v1/message/{messages[0]['ID']}")["Text"]
    link = re.search(rf"{re.escape(REALM)}/login-actions/action-token\S+", text)
    assert link, text
    return link[0]


def lifetime(link: str) -> int:
    token = claims(parse_qs(urlsplit(link).query)["key"][0])
    return token["exp"] - token["iat"]


def test_link_to_confirm_an_address_is_valid_for_a_day(stack: Stack) -> None:
    email = "slow.reader@example.com"
    browser = Browser()
    page = browser.open(login_url(pkce()[1], page="registrations"))
    browser.submit(
        page, "kc-register-form", {"email": email, "firstName": "Slow", "lastName": "Reader"}
    )

    assert lifetime(emailed_link(stack, email)) == 24 * 60 * 60


def test_link_to_reset_a_password_is_valid_for_five_minutes(stack: Stack) -> None:
    browser = Browser()
    page = browser.open(login_url(pkce()[1], page="forgot-credentials"))
    browser.submit(page, "kc-reset-password-form", {"username": "ben@example.com"})

    assert lifetime(emailed_link(stack, "ben@example.com")) == 5 * 60


def test_new_user_signs_up_with_a_verified_email(stack: Stack) -> None:
    email = "new.person@example.com"
    browser = Browser()
    page = browser.open(login_url(pkce()[1], page="registrations"))
    page = browser.submit(
        page, "kc-register-form", {"email": email, "firstName": "New", "lastName": "Person"}
    )
    assert "code" not in parse_qs(urlsplit(page.location).query), "signed in without the email"

    # Keycloak asks for the password only after the link in the email was opened.
    page = browser.open(emailed_link(stack, email))
    too_short = "elevenchars"
    page = browser.submit(
        page, "kc-passwd-update-form", {"password-new": too_short, "password-confirm": too_short}
    )
    page = browser.submit(
        page, "kc-passwd-update-form", {"password-new": PASSWORD, "password-confirm": PASSWORD}
    )

    assert callback_parameters(page)["code"]
    assert claims(sign_in(email).id)["email_verified"] is True
