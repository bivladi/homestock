"""A person signs in through the BFF and sees their own name (spec 2.1, step 3)."""

from urllib.parse import urlsplit

import pytest
from client import Browser
from conftest import APP, REALM, Keycloak, Stack, wait_until_expired

pytestmark = [pytest.mark.docker, pytest.mark.usefixtures("stack")]


def signed_in_as_anna(return_to: str = "/") -> Browser:
    browser = Browser()
    page = browser.sign_in("anna@example.com", return_to)
    assert page.status == 200, page
    return browser


def test_user_sees_own_name() -> None:
    browser = signed_in_as_anna()

    me = browser.open("/api/me")
    assert me.status == 200
    assert me.json()["name"] == "Anna Adams"
    assert me.json()["client"] == "homestock-bff"

    # The agent asks Java on Anna's behalf, and Java knows it was the agent.
    whoami = browser.open("/api/agent/whoami")
    assert whoami.status == 200
    assert whoami.json()["id"] == me.json()["id"]
    assert whoami.json()["client"] == "homestock-agent"


def test_browser_never_holds_a_token() -> None:
    browser = signed_in_as_anna()
    me = browser.open("/api/me")

    # Tokens are JSON Web Tokens, which start with "eyJ" when encoded. Keycloak's own sign-in
    # cookies are left out: Keycloak sets them for itself, and browsers do not separate ports.
    ours = [c for c in browser.cookies if not c.name.startswith(("KEYCLOAK_", "AUTH_SESSION"))]
    assert {c.name for c in ours if c.value.startswith("eyJ")} == set()
    assert "eyJ" not in me.text
    assert browser.cookie("SESSION")


def test_returns_to_the_page_it_came_from() -> None:
    browser = Browser()

    page = browser.sign_in("anna@example.com", "/households/7?tab=members")

    assert page.status == 200
    assert page.url == f"{APP}/households/7?tab=members"


def test_session_survives_a_restart_of_the_bff(stack: Stack) -> None:
    browser = signed_in_as_anna()

    stack.restart("bff")

    assert browser.open("/api/me").status == 200


def test_session_outlives_its_tokens(short_tokens: int) -> None:
    browser = signed_in_as_anna()
    assert browser.open("/api/me").status == 200

    wait_until_expired(short_tokens)

    # The BFF refreshes the login token and exchanges it again.
    assert browser.open("/api/me").status == 200
    assert browser.open("/api/agent/whoami").status == 200


def test_ended_keycloak_session_gives_401(keycloak: Keycloak, short_tokens: int) -> None:
    browser = signed_in_as_anna()
    assert browser.open("/api/me").status == 200

    keycloak.call("POST", f"/users/{keycloak.user_id('anna@example.com')}/logout")
    wait_until_expired(short_tokens)

    assert browser.open("/api/me").status == 401
    assert browser.open("/api/me").status == 401


def test_sign_out_ends_both_sessions() -> None:
    browser = signed_in_as_anna()
    browser.open("/api/me")

    answer = browser.sign_out()

    assert answer.status == 202
    keycloak_sign_out = answer.headers["Location"]
    assert keycloak_sign_out.startswith(f"{REALM}/protocol/openid-connect/logout?")
    back = browser.open(keycloak_sign_out)
    assert urlsplit(back.url)[:3] == urlsplit(APP + "/")[:3]
    assert browser.open("/api/me").status == 401
    # Keycloak asks for the password again, instead of signing in silently.
    again = browser.open("/oauth2/authorization/homestock")
    assert 'id="kc-form-login"' in again.text


def test_signed_out_visitor_gets_401_without_a_redirect() -> None:
    page = Browser().open("/api/me")

    assert page.status == 401
    assert page.url == f"{APP}/api/me"
