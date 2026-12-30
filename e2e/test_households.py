"""Households through Traefik and the BFF, as the web app calls them (spec 2.2, step 4)."""

import uuid

import pytest
from client import Browser

pytestmark = [pytest.mark.docker, pytest.mark.usefixtures("stack")]


def signed_in(email: str) -> Browser:
    browser = Browser()
    assert browser.sign_in(email).status == 200
    return browser


def new_household(browser: Browser) -> dict:  # type: ignore[type-arg]
    # A new name each time, because the suite's database lives as long as the stack.
    name = f"Home {uuid.uuid4().hex[:8]}"
    body = {"name": name, "timezone": "Europe/Berlin", "currency": "EUR"}
    page = browser.send_json("POST", "/api/households", body)
    assert page.status == 201, page
    household: dict = page.json()  # type: ignore[type-arg]
    assert household["name"] == name
    return household


def test_owner_creates_and_lists() -> None:
    anna = signed_in("anna@example.com")

    household = new_household(anna)

    assert household["role"] == "OWNER"
    listed = anna.open("/api/households")
    assert listed.status == 200
    summary = {"id": household["id"], "name": household["name"], "role": "OWNER", "toBuy": 0}
    assert summary in listed.json()


def test_other_user_gets_404() -> None:
    household = new_household(signed_in("anna@example.com"))
    ben = signed_in("ben@example.com")

    page = ben.open(f"/api/households/{household['id']}")

    assert page.status == 404
    assert page.json()["code"] == "household-not-found"
    assert household["id"] not in ben.open("/api/households").text


def test_change_without_csrf_header_is_refused() -> None:
    anna = signed_in("anna@example.com")
    household = new_household(anna)
    path = f"/api/households/{household['id']}"

    page = anna.send_json("PATCH", path, {"version": 0, "name": "Stolen"}, csrf=False)

    assert page.status == 403
    assert anna.open(path).json()["name"] == household["name"]


def test_stale_version_gets_409() -> None:
    anna = signed_in("anna@example.com")
    household = new_household(anna)
    path = f"/api/households/{household['id']}"

    first = anna.send_json("PATCH", path, {"version": 0, "name": "First"})
    second = anna.send_json("PATCH", path, {"version": 0, "name": "Second"})

    assert first.status == 200, first
    assert first.json()["version"] == 1
    assert second.status == 409
    assert second.json()["code"] == "version-conflict"
    assert anna.open(path).json()["name"] == "First"
