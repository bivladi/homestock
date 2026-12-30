"""Login settings that are easy to loosen by accident. These checks need no running Docker."""

import json

import pytest
from conftest import REALM_FILE

REALM = json.loads(REALM_FILE.read_text(encoding="utf-8"))
CLIENTS = {client["clientId"]: client for client in REALM["clients"]}


def test_realm_protects_accounts() -> None:
    assert REALM["verifyEmail"] is True
    assert REALM["bruteForceProtected"] is True
    assert REALM["passwordPolicy"] == "length(12)"
    assert REALM["accessTokenLifespan"] <= 300


def test_only_the_link_that_confirms_an_address_lives_long() -> None:
    assert REALM["attributes"]["actionTokenGeneratedByUserLifespan.verify-email"] == "86400"
    assert REALM["actionTokenGeneratedByUserLifespan"] == 300


def test_only_known_clients_exist() -> None:
    assert sorted(CLIENTS) == ["homestock-agent", "homestock-bff", "homestock-core"]


@pytest.mark.parametrize(
    ("client", "browser_login", "token_exchange", "optional_scopes"),
    [
        ("homestock-bff", True, True, ["homestock-core-access", "homestock-agent-access"]),
        ("homestock-agent", False, True, ["homestock-core-access"]),
        ("homestock-core", False, False, []),
    ],
)
def test_client_can_do_only_what_it_needs(
    client: str, browser_login: bool, token_exchange: bool, optional_scopes: list[str]
) -> None:
    settings = CLIENTS[client]
    exchange = settings.get("attributes", {}).get("standard.token.exchange.enabled", "false")

    assert settings["standardFlowEnabled"] is browser_login
    assert exchange == str(token_exchange).lower()
    assert settings["optionalClientScopes"] == optional_scopes
    assert settings["defaultClientScopes"] == ["basic", "profile", "email"]
    for unused in [
        "publicClient",
        "implicitFlowEnabled",
        "directAccessGrantsEnabled",
        "serviceAccountsEnabled",
        "fullScopeAllowed",
    ]:
        assert settings[unused] is False, unused


def test_keycloak_pages_link_back_to_homestock() -> None:
    """Whoever confirms a new account on another device ends on a page of Keycloak."""
    assert CLIENTS["homestock-bff"]["baseUrl"] == "${HOMESTOCK_URL}/"


def test_login_returns_only_to_the_bff() -> None:
    bff = CLIENTS["homestock-bff"]

    assert bff["redirectUris"] == ["${HOMESTOCK_URL}/login/oauth2/code/homestock"]
    assert bff["attributes"]["post.logout.redirect.uris"] == "${HOMESTOCK_URL}/"
    assert bff["attributes"]["pkce.code.challenge.method"] == "S256"
