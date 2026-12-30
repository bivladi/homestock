"""Items, places and amounts of a household, in a real browser (phase 1, spec 2.1 to 2.6)."""

from typing import Any

import pytest
from conftest import Mailbox, NewPerson, Stack
from playwright.sync_api import Page, expect
from screens import add_item, come_back_to_the_tab, open_tab, sign_in
from test_households import new_household, signed_in
from test_invitations import accept, invite, token_in

pytestmark = [pytest.mark.docker, pytest.mark.usefixtures("stack")]


@pytest.fixture
def household() -> dict[str, Any]:
    return new_household(signed_in("anna@example.com"))


def join_as_ben(household: dict[str, Any], mailbox: Mailbox, role: str) -> None:
    invite(signed_in("anna@example.com"), household, "ben@example.com", role)
    token = token_in(mailbox.wait_for("ben@example.com"))
    assert accept(signed_in("ben@example.com"), token).status == 200


def opened(new_person: NewPerson, email: str, household: dict[str, Any]) -> Page:
    page = new_person()
    page.goto(f"/households/{household['id']}")
    sign_in(page, email)
    expect(page.get_by_role("heading", name="Items")).to_be_visible()
    return page


def test_member_adds_and_finds_items(
    new_person: NewPerson, household: dict[str, Any], mailbox: Mailbox
) -> None:
    join_as_ben(household, mailbox, "MEMBER")
    ben = opened(new_person, "ben@example.com", household)

    add_item(ben, "Toilet paper", 8, unit="rolls", new_place="Bathroom")
    add_item(ben, "Dish soap", 1)

    # A refused save leaves the keyboard on the field to correct.
    ben.get_by_role("link", name="Add item").click()
    name = ben.get_by_role("textbox", name="Name", exact=True)
    name.fill("dish soap")
    ben.get_by_role("textbox", name="Amount").fill("1")
    ben.get_by_role("button", name="Add item").click()
    expect(name).to_have_accessible_description("This name is already in use.")
    expect(name).to_be_focused()
    ben.get_by_role("link", name="Items").last.click()

    items = ben.get_by_role("main").get_by_role("listitem")
    expect(items).to_have_count(2)
    ben.get_by_role("checkbox", name="Low only").check()
    expect(items).to_have_count(1)
    expect(items).to_contain_text("Dish soap")
    ben.get_by_role("checkbox", name="Low only").uncheck()
    ben.get_by_role("combobox", name="Place").select_option("Bathroom")
    expect(items).to_have_count(1)
    expect(items).to_contain_text("Toilet paper")
    expect(items).to_contain_text("8 rolls")

    anna = opened(new_person, "anna@example.com", household)
    expect(anna.get_by_role("link", name="Toilet paper")).to_be_visible()
    expect(anna.get_by_role("link", name="Dish soap")).to_be_visible()


def test_two_people_use_things_up(
    new_person: NewPerson, household: dict[str, Any], mailbox: Mailbox
) -> None:
    join_as_ben(household, mailbox, "MEMBER")
    anna = opened(new_person, "anna@example.com", household)
    add_item(anna, "Dish soap", 2)
    add_item(anna, "Olive oil", None)

    ben = opened(new_person, "ben@example.com", household)
    soap = ben.get_by_role("listitem").filter(has_text="Dish soap")
    use_one = ben.get_by_role("button", name="Use one Dish soap")
    use_one.click()
    expect(soap).to_contain_text("low")
    expect(use_one).to_be_focused()
    expect(ben.get_by_role("status")).to_have_text("Used 1 Dish soap, 1 left.")

    open_tab(anna, "Activity")
    used = anna.get_by_role("listitem").filter(has_text="used 1 Dish soap, 1 left")
    expect(used).to_contain_text("Ben")
    used.get_by_role("button", name="Undo").click()
    expect(anna.get_by_role("status")).to_have_text("Undone.")
    expect(used).to_contain_text("undone")
    # The button is gone, and the keyboard stays on the change.
    expect(used).to_be_focused()

    expect(soap).to_contain_text("low")
    come_back_to_the_tab(ben)
    expect(soap).not_to_contain_text("low")

    open_tab(anna, "Items")
    anna.get_by_role("link", name="Olive oil").click()
    anna.get_by_role("button", name="Running low").click()
    expect(anna.get_by_role("button", name="Not running low")).to_be_visible()
    expect(anna.get_by_role("listitem").first).to_contain_text("marked Olive oil as running low")
    # Her own mark does not make her form outdated.
    anna.get_by_role("link", name="Edit").click()
    anna.get_by_role("textbox", name="Unit").fill("bottles")
    anna.get_by_role("button", name="Save").click()
    anna.get_by_role("button", name="Correct").click()
    anna.get_by_role("checkbox", name="Count this item").check()
    anna.get_by_role("textbox", name="Amount").fill("3")
    anna.get_by_role("button", name="Save").click()
    expect(anna.get_by_role("main")).to_contain_text("3 bottles")
    expect(anna.get_by_role("button", name="Correct")).to_be_focused()

    come_back_to_the_tab(ben)
    ben.get_by_role("checkbox", name="Low only").check()
    items = ben.get_by_role("main").get_by_role("listitem")
    expect(items).to_have_count(1)
    expect(items).to_contain_text("Olive oil")


def test_viewer_only_sees_items(
    new_person: NewPerson, household: dict[str, Any], mailbox: Mailbox
) -> None:
    anna = opened(new_person, "anna@example.com", household)
    add_item(anna, "Toilet paper", 8, unit="rolls", new_place="Bathroom")
    join_as_ben(household, mailbox, "VIEWER")

    ben = opened(new_person, "ben@example.com", household)

    main = ben.get_by_role("main")
    expect(main.get_by_role("listitem")).to_contain_text("8 rolls")
    expect(main.get_by_role("link", name="Add item")).to_have_count(0)
    main.get_by_role("link", name="Toilet paper").click()
    expect(main.get_by_role("definition").filter(has_text="Bathroom")).to_be_visible()
    expect(main.get_by_role("button")).to_have_count(0)
    expect(main.get_by_role("textbox")).to_have_count(0)
    # Hiding is a convenience. The server refuses the change anyway.
    refused = [
        post(ben, f"/api/households/{household['id']}/{things}", body)
        for things, body in [
            ("items", {"name": "Tea"}),
            ("changes", {"type": "USED", "itemId": ben.url.rsplit("/", 1)[1]}),
        ]
    ]
    assert refused == [[403, "not-allowed"]] * 2

    open_tab(ben, "Activity")
    expect(main.get_by_role("listitem")).to_contain_text("added Toilet paper, 8 there")
    expect(main.get_by_role("button")).to_have_count(0)


def post(page: Page, path: str, body: dict[str, Any]) -> Any:
    """What the server answers to a change that the page does not offer: status and code."""
    return page.evaluate(
        """async ([path, body]) => {
          const token = document.cookie.match(/XSRF-TOKEN=([^;]+)/)[1];
          const answer = await fetch(path, {
            method: "POST",
            headers: {
              "Content-Type": "application/json",
              "Idempotency-Key": crypto.randomUUID(),
              "X-XSRF-TOKEN": token,
            },
            body: JSON.stringify(body),
          });
          return [answer.status, (await answer.json()).code];
        }""",
        [path, body],
    )


def fill_with_items(stack: Stack, household: dict[str, Any]) -> None:
    """As many items as a household may have, with the longest names, in one step."""
    insert = f"""
      insert into core.item (household_id, name, unit, amount, minimum)
      select '{household["id"]}', rpad(n || '-', 80, 'x'), rpad('', 20, 'y'), 9999, 2
      from generate_series(1, 1000) n;
      insert into core.place (household_id, name, idempotency_key)
      values ('{household["id"]}', rpad('', 80, 'z'), uuidv7());
      insert into core.item_place (item_id, place_id)
      select i.id, p.id from core.item i join core.place p using (household_id)
      where household_id = '{household["id"]}' and i.name like '777-%'"""
    stack.compose(
        *["exec", "--no-TTY", "postgres", "psql", "--username=postgres", "--dbname=homestock"],
        *["--set=ON_ERROR_STOP=1", f"--command={insert}"],
    )


def assert_fits(page: Page) -> None:
    widths = page.evaluate("[document.documentElement.scrollWidth, window.innerWidth]")
    assert widths[0] <= widths[1], "The page is wider than the screen"


def test_a_full_household_on_a_phone(
    new_person: NewPerson, household: dict[str, Any], stack: Stack, mailbox: Mailbox
) -> None:
    join_as_ben(household, mailbox, "VIEWER")
    fill_with_items(stack, household)
    anna = opened(new_person, "anna@example.com", household)
    items = anna.get_by_role("main").get_by_role("listitem")
    expect(items).to_have_count(1000)
    assert_fits(anna)

    anna.get_by_role("searchbox", name="Search").fill("777-")
    expect(items).to_have_count(1, timeout=1000)

    anna.get_by_role("searchbox", name="Search").fill("")
    expect(items).to_have_count(1000)
    long_name = items.filter(has_text="777-")
    # Settled first, so that the tap is measured and not the drawing of a thousand rows.
    long_name.scroll_into_view_if_needed()
    long_name.get_by_role("button").click()
    expect(long_name).to_contain_text("9998", timeout=1000)
    expect(anna.get_by_role("button", name="Undo")).to_be_in_viewport()
    assert_fits(anna)
    open_tab(anna, "Activity")
    expect(items.first).to_contain_text("777-")
    assert_fits(anna)
    items.first.get_by_role("link").click()
    anna.get_by_role("button", name="Correct").click()
    expect(anna.get_by_role("textbox", name="Amount")).to_be_focused()
    assert_fits(anna)
    anna.get_by_role("button", name="Cancel").click()
    expect(anna.get_by_role("listitem").first).to_contain_text("used 1")
    assert_fits(anna)
    anna.get_by_role("link", name="Edit").click()
    expect(anna.get_by_role("textbox", name="Name", exact=True)).to_be_visible()
    assert_fits(anna)
    anna.go_back()
    anna.get_by_role("button", name="Remove item").click()
    expect(anna.get_by_role("group", name="Remove 777-")).to_be_visible()
    assert_fits(anna)

    ben = opened(new_person, "ben@example.com", household)
    ben.goto(anna.url)
    expect(ben.get_by_role("definition").filter(has_text="zzz")).to_be_visible()
    assert_fits(ben)
