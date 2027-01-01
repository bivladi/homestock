"""What a person does on the screens of Homestock and Keycloak, in a real browser."""

from conftest import PASSWORD
from playwright.sync_api import Page, expect


def sign_in(page: Page, email: str, password: str = PASSWORD) -> None:
    """From a page of Homestock that offers to sign in."""
    page.get_by_role("link", name="Sign in").click()
    page.get_by_label("Email").fill(email)
    page.get_by_role("textbox", name="Password").fill(password)
    page.get_by_role("button", name="Sign In").click()
    expect(page.get_by_role("button", name="Sign out")).to_be_visible()


def register(page: Page, email: str, first: str, last: str) -> None:
    """From the same page, up to the moment when Keycloak has sent its email."""
    page.get_by_role("link", name="Sign in").click()
    page.get_by_role("link", name="Register").click()
    page.get_by_label("Email").fill(email)
    page.get_by_label("First name").fill(first)
    page.get_by_label("Last name").fill(last)
    page.get_by_role("button", name="Register").click()
    expect(page.get_by_role("heading", name="Email verification")).to_be_visible()


def choose_password(page: Page) -> None:
    """Keycloak asks a new person for a password only after they confirmed their address."""
    page.get_by_label("New Password").fill(PASSWORD)
    page.get_by_label("Confirm password").fill(PASSWORD)
    page.get_by_role("button", name="Submit").click()


def create_household(page: Page, name: str) -> None:
    """From the home page of someone without a household, or from its "New" form."""
    new, field = page.get_by_role("button", name="New"), page.get_by_label("Name")
    expect(new.or_(field)).to_be_visible()
    if new.is_visible():
        new.click()
    field.fill(name)
    page.get_by_role("button", name="Create").click()
    expect(page.get_by_role("heading", name=name)).to_be_visible()


def open_tab(page: Page, name: str) -> None:
    """On the page of a household."""
    page.get_by_role("navigation", name="Household").get_by_role("link", name=name).click()


def invite(page: Page, email: str, role: str) -> None:
    open_tab(page, "Settings")
    page.get_by_label("Email").fill(email)
    page.get_by_label("Role", exact=True).select_option(role)
    page.get_by_role("button", name="Invite").click()
    expect(page.get_by_role("status")).to_have_text(f"Invited {email}.")


def delete_household(page: Page, name: str, members: int) -> None:
    """On the tab "Settings" of its owner. Ends on the home page."""
    page.get_by_role("button", name="Delete…").click()
    expect(page.get_by_text(f"for all {members} members")).to_be_visible()
    assert_fits(page)
    page.get_by_label("Type the name").fill(name)
    page.get_by_role("button", name="Delete for good").click()
    expect(page.get_by_role("status")).to_have_text(f"{name} was deleted.")


def act_on(page: Page, action: str, name: str, quantity: int | None = None) -> None:
    """Orders, buys, or lets arrive on the tab "To buy". A counted item needs a number."""
    page.get_by_role("button", name=f"{action}: {name}").click()
    if quantity is not None:
        # The suggestion is selected, so typing replaces it.
        expect(page.get_by_role("textbox", name="How many?")).to_be_focused()
        page.keyboard.type(str(quantity))
        page.get_by_role("button", name=action, exact=True).click()


def come_back_to_the_tab(page: Page) -> None:
    """As if the person had looked at another browser tab. The page then loads again."""
    page.evaluate("window.dispatchEvent(new Event('visibilitychange', { bubbles: true }))")


def add_item(
    page: Page, name: str, amount: int | None, unit: str = "", new_place: str = ""
) -> None:
    """From the tab "Items", and back to it. Without an amount, it is not counted."""
    page.get_by_role("link", name="Add item").click()
    page.get_by_role("textbox", name="Name", exact=True).fill(name)
    if amount is None:
        page.get_by_role("checkbox", name="Count this item").uncheck()
    else:
        page.get_by_role("textbox", name="Amount").fill(str(amount))
    page.get_by_role("textbox", name="Unit").fill(unit)
    if new_place:
        page.get_by_role("textbox", name="New place").fill(new_place)
        page.get_by_role("button", name="Add place").click()
        expect(page.get_by_role("checkbox", name=new_place)).to_be_checked()
    page.get_by_role("button", name="Add item").click()
    expect(page.get_by_role("link", name=name)).to_be_visible()


def assert_fits(page: Page) -> None:
    widths = page.evaluate("[document.documentElement.scrollWidth, window.innerWidth]")
    assert widths[0] <= widths[1], "The page is wider than the screen"


def run_out_and_restock(anna: Page, ben: Page, household: str) -> None:
    """The gate of phase 1, spec 1: two people do not run out of toilet paper.

    Both are on the tab "Items" of a household whose only item is "Toilet paper": 2 rolls of at
    least 2. Anna owns the household, and Ben is a member.
    """
    tabs = ben.get_by_role("navigation", name="Household")
    expect(tabs.get_by_role("link", name="To buy", exact=True)).to_be_visible()

    ben.get_by_role("button", name="Use one Toilet paper").click()
    expect(tabs.get_by_role("link", name="To buy 1")).to_be_visible()

    anna.get_by_role("link", name="Your households").click()
    home = anna.get_by_role("listitem").filter(has=anna.get_by_role("link", name=household))
    expect(home.filter(has_text="1 to buy").first).to_be_visible()
    home.get_by_role("link", name=household).click()
    to_buy = anna.get_by_role("list", name="To buy").get_by_role("listitem")
    expect(to_buy).to_contain_text("1 left, minimum 2")
    act_on(anna, "Ordered", "Toilet paper", 8)
    expect(anna.get_by_role("status")).to_have_text("Ordered 8 Toilet paper.")
    expect(anna.get_by_role("heading", name="To buy")).to_be_focused()
    assert_fits(anna)

    open_tab(ben, "To buy")
    on_its_way = ben.get_by_role("list", name="On its way").get_by_role("listitem")
    expect(on_its_way).to_contain_text("8, ordered by Anna")
    act_on(ben, "Arrived", "Toilet paper", 8)
    expect(ben.get_by_role("status")).to_have_text("8 Toilet paper arrived, 9 left.")
    expect(ben.get_by_role("main")).to_contain_text("Nothing to buy.")

    open_tab(anna, "Activity")
    happened = anna.get_by_role("main").get_by_role("listitem")
    expect(happened.nth(0)).to_contain_text("received 8 Toilet paper, 9 left")
    expect(happened.nth(0)).to_contain_text("Ben")
    expect(happened.nth(1)).to_contain_text("used 1 Toilet paper, 1 left")

    # It was a mistake: the order is on its way again, as Anna ordered it.
    ben.get_by_role("button", name="Undo").click()
    expect(on_its_way).to_contain_text("8, ordered by Anna")
    open_tab(ben, "Items")
    expect(ben.get_by_role("main").get_by_role("listitem")).to_contain_text("1 rolls")
