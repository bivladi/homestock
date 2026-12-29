"""What people see, in a real browser (spec 4). Data is prepared through the API, to be quick."""

import re
import time
import uuid
from typing import Any

import pytest
from conftest import APP, Mailbox, NewPerson, Stack
from playwright.sync_api import Page, expect
from screens import sign_in
from test_households import new_household, signed_in
from test_invitations import accept, invite, token_in

pytestmark = [pytest.mark.docker, pytest.mark.usefixtures("stack")]


@pytest.fixture
def household() -> dict[str, Any]:
    return new_household(signed_in("anna@example.com"))


def opened(new_person: NewPerson, email: str, path: str) -> Page:
    page = new_person()
    page.goto(path)
    sign_in(page, email)
    return page


def test_viewer_sees_no_controls(
    new_person: NewPerson, household: dict[str, Any], mailbox: Mailbox
) -> None:
    invite(signed_in("anna@example.com"), household, "ben@example.com", "VIEWER")
    token = token_in(mailbox.wait_for("ben@example.com"))
    assert accept(signed_in("ben@example.com"), token).status == 200

    ben = opened(new_person, "ben@example.com", f"/households/{household['id']}/settings")

    expect(ben.get_by_role("heading", name=household["name"])).to_be_visible()
    expect(ben.get_by_role("listitem", name="Anna Adams")).to_contain_text("OWNER")
    expect(ben.get_by_role("listitem", name="Ben Brown")).to_contain_text("VIEWER")
    for heading in ["Settings", "Pending invitations"]:
        expect(ben.get_by_role("heading", name=heading)).to_have_count(0)
    expect(ben.get_by_role("combobox")).to_have_count(0)
    for button in ["Save", "Invite", re.compile("^Remove")]:
        expect(ben.get_by_role("button", name=button)).to_have_count(0)
    # Hiding is a convenience. The server refuses the change anyway.
    refused = ben.evaluate(
        """async ([path, version]) => {
          const token = document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1];
          const answer = await fetch(path, {
            method: "PATCH",
            headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": token },
            body: JSON.stringify({ version, name: "Changed" }),
          });
          return [answer.status, (await answer.json()).code];
        }""",
        [f"/api/households/{household['id']}", household["version"]],
    )
    assert refused == [403, "not-allowed"]


def test_non_member_sees_not_found(new_person: NewPerson, household: dict[str, Any]) -> None:
    ben = opened(new_person, "ben@example.com", f"/households/{household['id']}")
    expect(ben.get_by_role("alert")).to_be_visible()
    of_a_real_household = ben.get_by_role("main").inner_text()

    ben.goto(f"/households/{uuid.uuid4()}")

    expect(ben.get_by_role("alert")).to_have_text(
        "This household does not exist, or you are not a member of it."
    )
    assert ben.get_by_role("main").inner_text() == of_a_real_household


def test_sign_out_ends_both_sessions(new_person: NewPerson, household: dict[str, Any]) -> None:
    anna = opened(new_person, "anna@example.com", f"/households/{household['id']}")
    name = anna.get_by_role("heading", name=household["name"])
    expect(name).to_be_visible()

    anna.get_by_role("button", name="Sign out").click()

    expect(anna.get_by_role("link", name="Sign in")).to_be_visible()
    expect(anna).to_have_url(f"{APP}/")
    anna.go_back()
    expect(anna.get_by_role("link", name="Sign in")).to_be_visible()
    expect(name).to_have_count(0)
    # Keycloak asks for the password again, instead of signing in silently.
    anna.get_by_role("link", name="Sign in").click()
    expect(anna.get_by_role("textbox", name="Password")).to_be_visible()


def test_closing_the_tab_ends_the_stream(new_person: NewPerson, stack: Stack) -> None:
    anna = opened(new_person, "anna@example.com", "/")
    started = time.time()

    anna.evaluate(
        """async () => {
          const answer = await fetch("/api/agent/stream-check?count=60");
          if (!answer.ok) throw new Error(`The stream answered ${answer.status}`);
          const reader = answer.body.pipeThrough(new TextDecoderStream()).getReader();
          let text = "";
          while (!text.includes("id: 2")) {
            const { done, value } = await reader.read();
            if (done) throw new Error("The stream ended early");
            text += value;
          }
          // Something still reads when the tab closes, as a page that shows an answer does.
          window.reading = (async () => { while (!(await reader.read()).done); })();
        }"""
    )
    assert "stream-check cancelled" not in stack.logs("agent", since=started - 1)
    anna.close()
    closed = time.time()

    while time.time() - closed < 5:
        if "stream-check cancelled" in stack.logs("agent", since=started - 1):
            break
        time.sleep(0.25)
    else:
        pytest.fail("Python kept streaming more than 5 seconds after the tab was closed")
