"""The gate of phase 0 (spec 1): a second person signs up through an invitation and joins."""

import uuid

import pytest
from conftest import APP, Mailbox, NewPerson
from playwright.sync_api import Page, expect
from screens import choose_password, create_household, invite, open_tab, register, sign_in

pytestmark = [pytest.mark.docker, pytest.mark.usefixtures("stack")]


@pytest.fixture
def household() -> str:
    return f"Home {uuid.uuid4().hex[:8]}"


@pytest.fixture
def anna(new_person: NewPerson, household: str) -> Page:
    """Anna, on the page of the household she has just created."""
    page = new_person()
    page.goto("/")
    sign_in(page, "anna@example.com")
    create_household(page, household)
    return page


@pytest.fixture
def address() -> str:
    return f"kim-{uuid.uuid4().hex[:8]}@example.com"


def accept(page: Page, household: str) -> None:
    offer = f'Anna Adams invited you to "{household}" as MEMBER'
    expect(page.get_by_text(offer)).to_be_visible()
    page.get_by_role("button", name="Accept").click()
    expect(page.get_by_role("heading", name="To buy")).to_be_visible()
    open_tab(page, "Settings")
    expect(page.get_by_role("listitem", name="Kim Kay")).to_contain_text("MEMBER")


def test_second_person_signs_up_and_joins(
    new_person: NewPerson, anna: Page, household: str, address: str, mailbox: Mailbox
) -> None:
    invite(anna, address, "MEMBER")

    kim = new_person()
    kim.goto(mailbox.link_for(address))
    expect(kim).to_have_url(f"{APP}/invitation")
    register(kim, address, "Kim", "Kay")
    # As a click in an email does: a new tab of the same browser.
    tab = kim.context.new_page()
    tab.goto(mailbox.link_for(address))
    choose_password(tab)
    accept(tab, household)

    assert tab.url == anna.url
    anna.reload()
    expect(anna.get_by_role("listitem", name="Kim Kay")).to_contain_text("MEMBER")
    expect(anna.get_by_text("No pending invitations.")).to_be_visible()


def test_confirming_on_another_device(
    new_person: NewPerson, anna: Page, household: str, address: str, mailbox: Mailbox
) -> None:
    invite(anna, address, "MEMBER")
    invitation = mailbox.link_for(address)
    laptop = new_person()
    laptop.goto(invitation)
    register(laptop, address, "Kim", "Kay")

    phone = new_person()
    phone.goto(mailbox.link_for(address))
    phone.get_by_role("link", name="Click here to proceed").click()
    choose_password(phone)
    phone.get_by_role("link", name="Back to Application").click()
    expect(phone).to_have_url(f"{APP}/")

    phone.goto(invitation)
    sign_in(phone, address)
    accept(phone, household)
