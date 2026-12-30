"""Homestock on a server, or in the local cluster: the gate of phase 1, and the closed doors.

Only through a browser, because nothing else is reachable there. `just test-cluster` and
docs/runbooks/server.md say how to run it.
"""

import http.client
import os
import re
import socket
import ssl
import uuid
from collections.abc import Iterator
from typing import Any
from urllib.parse import urlencode, urlsplit
from urllib.request import Request, urlopen

import pytest
from conftest import Mailbox, NewPerson
from playwright.sync_api import Page, expect
from screens import add_item, create_household, invite, open_tab, run_out_and_restock, sign_in

URL = os.environ.get("ONLINE_URL", "")
AUTH_URL = os.environ.get("ONLINE_AUTH_URL", "")
ANNA, BEN = "anna@example.com", "ben@example.com"


@pytest.fixture(scope="session")
def stack() -> Iterator[None]:
    """Nothing to start: the application already runs."""
    assert URL and AUTH_URL, "ONLINE_URL and ONLINE_AUTH_URL say where Homestock runs"
    yield None


@pytest.fixture(scope="session")
def site() -> dict[str, Any]:
    # The local cluster signs its own certificate.
    return {"base_url": URL, "ignore_https_errors": bool(os.environ.get("ONLINE_INSECURE"))}


@pytest.fixture(scope="session")
def password() -> str:
    return os.environ["ONLINE_PASSWORD"]


@pytest.fixture
def mailbox() -> Mailbox:
    """Without old emails to Ben. Others stay: somebody may be trying the application."""
    url = os.environ["ONLINE_MAILPIT_URL"]
    old = Request(f"{url}/api/v1/search?{urlencode({'query': f'to:{BEN}'})}", method="DELETE")
    with urlopen(old, timeout=30):
        pass
    return Mailbox(url)


def test_household_does_not_run_out(new_person: NewPerson, mailbox: Mailbox, password: str) -> None:
    household = f"Home {uuid.uuid4().hex[:8]}"
    anna = new_person()
    anna.goto("/")
    sign_in(anna, ANNA, password)
    create_household(anna, household)
    open_tab(anna, "Items")
    add_item(anna, "Toilet paper", 2, unit="rolls")
    items = anna.url
    invite(anna, BEN, "MEMBER")

    ben = new_person()
    ben.goto(mailbox.link_for(BEN))
    sign_in(ben, BEN, password)
    expect(ben.get_by_text(f'"{household}" as MEMBER')).to_be_visible()
    ben.get_by_role("button", name="Accept").click()
    expect(ben.get_by_role("heading", name="To buy")).to_be_visible()
    open_tab(ben, "Items")
    anna.goto(items)

    run_out_and_restock(anna, ben, household)


def test_nobody_can_register(new_person: NewPerson) -> None:
    page = new_person()
    page.goto("/")
    page.get_by_role("link", name="Sign in").click()
    expect(page.get_by_role("button", name="Sign In")).to_be_visible()
    expect(page.get_by_role("link", name="Register")).to_have_count(0)

    # The address of the form, without the link to it.
    query = {
        "client_id": "homestock-bff",
        "response_type": "code",
        "scope": "openid",
        "redirect_uri": f"{URL}/login/oauth2/code/homestock",
        "code_challenge": "a" * 43,
        "code_challenge_method": "S256",
    }
    page.goto(
        f"{AUTH_URL}/realms/homestock/protocol/openid-connect/registrations?{urlencode(query)}"
    )
    expect(page.get_by_text("Registration not allowed")).to_be_visible()
    expect(page.get_by_label("First name")).to_have_count(0)


@pytest.mark.parametrize(
    "path",
    [
        "/",
        "/admin/",
        "/admin/master/console/",
        "/realms/master/",
        "/realms/master/protocol/openid-connect/auth",
        "/metrics",
        "/health",
        "/health/ready",
    ],
)
def test_only_the_login_of_keycloak_is_reachable(new_person: NewPerson, path: str) -> None:
    response = new_person().goto(f"{AUTH_URL}{path}")

    assert response is not None
    assert response.status == 404


def status_of_raw_path(path: str) -> int:
    """A browser tidies up a path before it sends it. An attacker does not."""
    host, port = urlsplit(AUTH_URL).hostname, urlsplit(AUTH_URL).port
    assert host
    context = ssl.create_default_context()
    if os.environ.get("ONLINE_INSECURE"):
        context = ssl._create_unverified_context()
    connection = http.client.HTTPSConnection(host, port, timeout=10, context=context)
    try:
        connection.request("GET", path)
        return connection.getresponse().status
    finally:
        connection.close()


@pytest.mark.parametrize("up", ["..", "%2e%2e", "%2E%2E", "..;", "x/../..", "..%2f..%2frealms"])
def test_no_detour_leads_to_the_admin_realm(up: str) -> None:
    ours = "/realms/homestock/.well-known/openid-configuration"
    assert status_of_raw_path(ours) == 200

    for path in [f"/realms/homestock/{up}/master/", f"/resources/{up}/admin/master/console/"]:
        assert status_of_raw_path(path) in (400, 404), path


def test_services_show_nothing_internal(new_person: NewPerson, password: str) -> None:
    page = new_person()
    page.goto("/")
    # Answered by the web app, which knows no such page, and not by a Java service.
    for path in ["/actuator", "/actuator/health", "/actuator/env"]:
        response = page.goto(path)
        assert response is not None
        assert "text/html" in response.headers["content-type"], path

    page.goto("/")
    sign_in(page, ANNA, password)
    status = "async (path) => (await fetch(path)).status"
    assert page.evaluate(status, "/api/me") == 200
    # The agent's endpoints for the end-to-end tests.
    for path in ["/api/agent/whoami", "/api/agent/stream-check", "/api/actuator/health"]:
        assert page.evaluate(status, path) == 404, path


def test_http_leads_to_https(new_person: NewPerson) -> None:
    http = os.environ.get("ONLINE_HTTP_URL", URL.replace("https://", "http://", 1))
    page = new_person()
    page.goto(f"{http}/households")

    assert page.url == f"{URL}/households"


def test_session_cookie_is_secure(new_person: NewPerson, password: str) -> None:
    page: Page = new_person()
    page.goto("/")
    sign_in(page, ANNA, password)

    [session] = [cookie for cookie in page.context.cookies(URL) if cookie["httpOnly"]]
    assert session["secure"] is True
    assert session["sameSite"] == "Lax"


def test_mailpit_is_not_reachable(new_person: NewPerson) -> None:
    host = urlsplit(URL).hostname
    assert host
    page = new_person()
    for address in [URL, AUTH_URL]:
        for path in ["/", "/mailpit", "/api/v1/messages"]:
            page.goto(f"{address}{path}")
            expect(page).not_to_have_title(re.compile("Mailpit"))
            assert '"messages_count"' not in page.content()

    if host.endswith(".localhost"):
        pytest.skip("on this computer, these ports may belong to the local stack")
    for port in [1025, 5432, 6443, 8025, 9000]:
        with pytest.raises(OSError):
            socket.create_connection((host, port), timeout=5).close()
