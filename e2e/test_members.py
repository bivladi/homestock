"""Members through Traefik and the BFF, as the web app calls them (spec 2.3, step 5a)."""

import pytest
from test_households import new_household, signed_in

pytestmark = [pytest.mark.docker, pytest.mark.usefixtures("stack")]


def members_path(household: dict) -> str:  # type: ignore[type-arg]
    return f"/api/households/{household['id']}/members"


def test_owner_is_listed() -> None:
    anna = signed_in("anna@example.com")
    household = new_household(anna)

    page = anna.open(members_path(household))

    assert page.status == 200
    [member] = page.json()
    assert member["role"] == "OWNER"
    assert member["userId"] == anna.open("/api/me").json()["id"]
    assert "email" not in member


def test_non_member_gets_404() -> None:
    household = new_household(signed_in("anna@example.com"))
    ben = signed_in("ben@example.com")

    page = ben.open(members_path(household))

    assert page.status == 404
    assert page.json()["code"] == "household-not-found"


def test_last_owner_cannot_leave() -> None:
    anna = signed_in("anna@example.com")
    household = new_household(anna)
    me = anna.open("/api/me").json()["id"]

    page = anna.send_json("DELETE", f"{members_path(household)}/{me}", None)

    assert page.status == 409
    assert page.json()["code"] == "last-owner"
    assert [m["role"] for m in anna.open(members_path(household)).json()] == ["OWNER"]
