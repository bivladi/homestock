"""Invitations through Traefik, the BFF and a real mail server (spec 2.4, step 5b)."""

import re
from typing import Any

import pytest
from client import Browser, Page
from conftest import APP, Mailbox
from test_households import new_household, signed_in

pytestmark = [pytest.mark.docker, pytest.mark.usefixtures("stack")]


def invite(caller: Browser, household: dict[str, Any], email: str, role: str = "MEMBER") -> None:
    path = f"/api/households/{household['id']}/invitations"
    page = caller.send_json("POST", path, {"email": email, "role": role})
    assert page.status == 201, page


def token_in(text: str) -> str:
    link = re.search(rf"{re.escape(APP)}/invitation#token=([\w-]+)", text)
    assert link, "The email has no link"
    return link[1]


def preview(caller: Browser, token: str) -> Page:
    return caller.send_json("POST", "/api/invitations/preview", {"token": token})


def accept(caller: Browser, token: str) -> Page:
    return caller.send_json("POST", "/api/invitations/accept", {"token": token})


def test_invited_person_joins(mailbox: Mailbox) -> None:
    anna = signed_in("anna@example.com")
    household = new_household(anna)
    invite(anna, household, "Ben@example.com")
    token = token_in(mailbox.wait_for("ben@example.com"))
    ben = signed_in("ben@example.com")

    offer = preview(ben, token)
    assert offer.status == 200
    assert offer.json() == {
        "householdName": household["name"],
        "role": "MEMBER",
        "invitedBy": anna.open("/api/me").json()["name"],
        "email": "ben@example.com",
    }

    accepted = accept(ben, token)
    assert accepted.status == 200
    assert accepted.json() == {"householdId": household["id"]}
    [joined] = [h for h in ben.open("/api/households").json() if h["id"] == household["id"]]
    assert joined["role"] == "MEMBER"
    members = anna.open(f"/api/households/{household['id']}/members").json()
    assert [m["userId"] for m in members if m["role"] == "MEMBER"] == [
        ben.open("/api/me").json()["id"]
    ]

    # As a member, he may not invite others.
    path = f"/api/households/{household['id']}/invitations"
    refused = ben.send_json("POST", path, {"email": "kim@example.com", "role": "VIEWER"})
    assert refused.status == 403
    assert refused.json()["code"] == "not-allowed"


def test_link_works_once(mailbox: Mailbox) -> None:
    anna = signed_in("anna@example.com")
    invite(anna, new_household(anna), "ben@example.com")
    token = token_in(mailbox.wait_for("ben@example.com"))
    ben = signed_in("ben@example.com")
    assert accept(ben, token).status == 200

    again = accept(ben, token)

    assert again.status == 404
    assert again.json()["code"] == "invitation-not-valid"


def test_another_account_is_refused(mailbox: Mailbox) -> None:
    anna = signed_in("anna@example.com")
    invite(anna, new_household(anna), "ben@example.com")
    token = token_in(mailbox.wait_for("ben@example.com"))

    page = accept(anna, token)

    assert page.status == 403
    assert page.json()["code"] == "wrong-account"
    # Nothing has changed: Ben can still accept.
    assert accept(signed_in("ben@example.com"), token).status == 200
