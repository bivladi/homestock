import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Link, MemoryRouter, Route, Routes } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import { HouseholdPage } from "./HouseholdPage";
import { Queries } from "../../testing/Queries";
import {
  anna,
  apartment,
  candles,
  fakeBff,
  inTurn,
  later,
  offline,
  paper,
  paperOrdered,
  paperToBuy,
  problem,
  sentBodies,
  usedPaper,
} from "../../testing/testing";

const noMembers = {
  [`GET /api/households/${apartment.id}/members`]: Response.json([]),
  [`GET /api/households/${apartment.id}/invitations`]: Response.json([]),
};

afterEach(() => {
  vi.unstubAllGlobals();
});

function renderPage(id: string, tab = "settings") {
  render(
    <Queries>
      <MemoryRouter initialEntries={[`/households/${id}/${tab}`]}>
        <Routes>
          <Route path="/households/:id/*" element={<HouseholdPage me={anna} />} />
        </Routes>
      </MemoryRouter>
    </Queries>,
  );
}

it("shows the details and the caller's own role", async () => {
  fakeBff({
    ...noMembers,
    [`GET /api/households/${apartment.id}`]: Response.json({ ...apartment, role: "VIEWER" }),
  });

  renderPage(apartment.id);

  expect(await screen.findByRole("heading", { name: "Apartment" })).toBeInTheDocument();
  expect(await screen.findByText("Your role: VIEWER")).toBeInTheDocument();
  expect(screen.getByText("Europe/Berlin")).toBeInTheDocument();
  expect(screen.getByText("EUR")).toBeInTheDocument();
  expect(screen.getByRole("link", { name: "Your households" })).toHaveAttribute("href", "/");
});

it("shows not found for 404", async () => {
  fakeBff({
    ...noMembers,
    "GET /api/households/x": problem(
      404,
      "household-not-found",
      "This household does not exist, or you are not a member of it.",
    ),
  });

  renderPage("x");

  expect(
    await screen.findByText("This household does not exist, or you are not a member of it."),
  ).toBeInTheDocument();
});

it.each(["VIEWER", "MEMBER"])("hides the settings from a %s", async (role) => {
  fakeBff({
    ...noMembers,
    [`GET /api/households/${apartment.id}`]: Response.json({ ...apartment, role }),
  });

  renderPage(apartment.id);

  expect(await screen.findByRole("heading", { name: "Apartment" })).toBeInTheDocument();
  expect(screen.queryByRole("heading", { name: "Settings" })).not.toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Save" })).not.toBeInTheDocument();
});

it("shows an owner the invitations", async () => {
  fakeBff({
    ...noMembers,
    [`GET /api/households/${apartment.id}`]: Response.json(apartment),
  });

  renderPage(apartment.id);

  expect(await screen.findByRole("heading", { name: "Pending invitations" })).toBeInTheDocument();
});

it.each(["ADMIN", "OWNER"])("lets an %s save changes", async (role) => {
  const changed = { ...apartment, role, name: "Flat", currency: "CHF", version: 1 };
  const fetchMock = fakeBff({
    ...noMembers,
    [`GET /api/households/${apartment.id}`]: Response.json({ ...apartment, role }),
    [`PATCH /api/households/${apartment.id}`]: Response.json(changed),
  });
  renderPage(apartment.id);

  const name = await screen.findByRole("textbox", { name: "Name" });
  expect(name).toHaveValue("Apartment");
  await userEvent.clear(name);
  await userEvent.type(name, "Flat");
  await userEvent.selectOptions(screen.getByRole("combobox", { name: "Currency" }), "CHF");
  await userEvent.click(screen.getByRole("button", { name: "Save" }));

  expect(await screen.findByRole("heading", { name: "Flat" })).toBeInTheDocument();
  expect(screen.getByRole("status")).toHaveTextContent("Saved.");
  expect(await sentBodies(fetchMock, `PATCH /api/households/${apartment.id}`)).toEqual([
    { version: 0, name: "Flat", currency: "CHF" },
  ]);
});

it("asks to reload when someone else changed the household first", async () => {
  fakeBff({
    ...noMembers,
    [`GET /api/households/${apartment.id}`]: Response.json(apartment),
    [`PATCH /api/households/${apartment.id}`]: problem(409, "version-conflict", "Conflict"),
  });
  renderPage(apartment.id);

  await userEvent.type(await screen.findByRole("textbox", { name: "Name" }), " 2");
  await userEvent.click(screen.getByRole("button", { name: "Save" }));

  expect(await screen.findByRole("alert")).toHaveTextContent(
    "Someone else changed this first. Reload to see the latest version.",
  );
});

it("shows the server's message next to the field it names", async () => {
  fakeBff({
    ...noMembers,
    [`GET /api/households/${apartment.id}`]: Response.json(apartment),
    [`PATCH /api/households/${apartment.id}`]: problem(
      400,
      "invalid-household",
      "This currency is not known.",
      "currency",
    ),
  });
  renderPage(apartment.id);

  await userEvent.selectOptions(await screen.findByRole("combobox", { name: "Currency" }), "CHF");
  await userEvent.click(screen.getByRole("button", { name: "Save" }));

  expect(await screen.findByText("This currency is not known.")).toBeInTheDocument();
  expect(screen.getByRole("combobox", { name: "Currency" })).toHaveAttribute(
    "aria-invalid",
    "true",
  );
});

const office = { ...apartment, id: "0196f000-0000-7000-8000-000000000002", name: "Office" };

function renderWithLinkToOffice() {
  render(
    <Queries>
      <MemoryRouter initialEntries={[`/households/${apartment.id}/settings`]}>
        <Link to={`/households/${office.id}/settings`}>Office</Link>
        <Routes>
          <Route path="/households/:id/*" element={<HouseholdPage me={anna} />} />
        </Routes>
      </MemoryRouter>
    </Queries>,
  );
}

it("shows the new household when the id changes, nothing of the old one", async () => {
  const officeAnswer = later(Response.json(office));
  fakeBff({
    ...noMembers,
    [`GET /api/households/${office.id}/members`]: Response.json([]),
    [`GET /api/households/${apartment.id}`]: Response.json(apartment),
    [`PATCH /api/households/${apartment.id}`]: Response.json({ ...apartment, version: 1 }),
    [`GET /api/households/${office.id}`]: officeAnswer.answer,
  });
  renderWithLinkToOffice();
  await userEvent.click(await screen.findByRole("button", { name: "Save" }));
  expect(await screen.findByText("Saved.")).toBeInTheDocument();

  await userEvent.click(screen.getByRole("link", { name: "Office" }));

  expect(screen.getByText("Loading…")).toBeInTheDocument();
  expect(screen.queryByRole("heading", { name: "Apartment" })).not.toBeInTheDocument();
  expect(screen.queryByText("Saved.")).not.toBeInTheDocument();
  officeAnswer.release();
  expect(await screen.findByRole("heading", { name: "Office" })).toBeInTheDocument();
});

it("ignores a late answer for the household it left", async () => {
  const apartmentAnswer = later(Response.json(apartment));
  fakeBff({
    ...noMembers,
    [`GET /api/households/${office.id}/members`]: Response.json([]),
    [`GET /api/households/${apartment.id}`]: apartmentAnswer.answer,
    [`GET /api/households/${office.id}`]: Response.json(office),
  });
  renderWithLinkToOffice();

  await userEvent.click(screen.getByRole("link", { name: "Office" }));
  expect(await screen.findByRole("heading", { name: "Office" })).toBeInTheDocument();
  apartmentAnswer.release();

  await new Promise((resolve) => setTimeout(resolve, 20));
  expect(screen.getByRole("heading", { name: "Office" })).toBeInTheDocument();
  expect(screen.queryByRole("heading", { name: "Apartment" })).not.toBeInTheDocument();
});

it("says so when the role no longer allows saving", async () => {
  fakeBff({
    ...noMembers,
    [`GET /api/households/${apartment.id}`]: Response.json(apartment),
    [`PATCH /api/households/${apartment.id}`]: problem(
      403,
      "not-allowed",
      "Your role does not allow changing this household's details.",
    ),
  });
  renderPage(apartment.id);

  await userEvent.click(await screen.findByRole("button", { name: "Save" }));

  expect(await screen.findByRole("alert")).toHaveTextContent("Your role does not allow this.");
});

it.each([
  ["saved", Response.json({ ...apartment, name: "Flat", version: 1 })],
  ["refused", problem(403, "not-allowed", "No.")],
])("keeps the new household when a late save of the old one is %s", async (_, answer) => {
  const save = later(answer);
  fakeBff({
    ...noMembers,
    [`GET /api/households/${office.id}/members`]: Response.json([]),
    [`GET /api/households/${apartment.id}`]: Response.json(apartment),
    [`GET /api/households/${office.id}`]: Response.json(office),
    [`PATCH /api/households/${apartment.id}`]: save.answer,
  });
  renderWithLinkToOffice();
  await userEvent.click(await screen.findByRole("button", { name: "Save" }));
  await userEvent.click(screen.getByRole("link", { name: "Office" }));
  expect(await screen.findByRole("heading", { name: "Office" })).toBeInTheDocument();

  save.release();

  await new Promise((resolve) => setTimeout(resolve, 20));
  expect(screen.getByRole("heading", { name: "Office" })).toBeInTheDocument();
  expect(screen.queryByText("Loading…")).not.toBeInTheDocument();
});

it("says so when the server cannot be reached, and lets the person save again", async () => {
  fakeBff({
    ...noMembers,
    [`GET /api/households/${apartment.id}`]: Response.json(apartment),
    [`PATCH /api/households/${apartment.id}`]: offline,
  });
  renderPage(apartment.id);

  await userEvent.click(await screen.findByRole("button", { name: "Save" }));

  expect(await screen.findByRole("alert")).toHaveTextContent("The server could not be reached.");
  expect(screen.getByRole("button", { name: "Save" })).toBeEnabled();
});

it("does not stay at Loading when the server cannot be reached", async () => {
  fakeBff({ [`GET /api/households/${apartment.id}`]: offline });

  renderPage(apartment.id);

  expect(await screen.findByRole("alert")).toBeInTheDocument();
  expect(screen.queryByText("Loading…")).not.toBeInTheDocument();
});

function tabs() {
  return within(screen.getByRole("navigation", { name: "Household" }));
}

it("opens what is to buy first, with tabs to the rest", async () => {
  fakeBff({
    ...noMembers,
    [`GET /api/households/${apartment.id}`]: Response.json(apartment),
  });
  renderPage(apartment.id, "");

  expect(await screen.findByRole("heading", { name: "To buy" })).toBeInTheDocument();
  expect(screen.getByRole("heading", { name: "Apartment" })).toBeInTheDocument();
  expect(tabs().getByRole("link", { name: "To buy" })).toHaveAttribute("aria-current", "page");
  expect(tabs().getByRole("link", { name: "Settings" })).not.toHaveAttribute("aria-current");
  expect(screen.queryByRole("heading", { name: "Members" })).not.toBeInTheDocument();

  await userEvent.click(tabs().getByRole("link", { name: "Settings" }));

  expect(await screen.findByRole("heading", { name: "Members" })).toBeInTheDocument();
  expect(tabs().getByRole("link", { name: "Settings" })).toHaveAttribute("aria-current", "page");
  expect(tabs().getByRole("link", { name: "Items" })).not.toHaveAttribute("aria-current");
});

it("has the activity between the items and the settings", async () => {
  fakeBff({
    [`GET /api/households/${apartment.id}`]: Response.json(apartment),
    [`GET /api/households/${apartment.id}/changes`]: Response.json({ changes: [], more: false }),
  });
  renderPage(apartment.id, "");
  await screen.findByRole("heading", { name: "To buy" });
  expect(
    tabs()
      .getAllByRole("link")
      .map((link) => link.textContent),
  ).toEqual(["To buy", "Items", "Activity", "Settings"]);
  await userEvent.click(tabs().getByRole("link", { name: "Activity" }));
  expect(await screen.findByText("Nothing has happened yet.")).toBeInTheDocument();
  expect(tabs().getByRole("link", { name: "Activity" })).toHaveAttribute("aria-current", "page");
});

it("shows no tabs for an unknown household", async () => {
  fakeBff({ "GET /api/households/x": problem(404, "household-not-found", "No.") });

  renderPage("x", "");

  expect(await screen.findByRole("alert")).toHaveTextContent("This household does not exist");
  expect(screen.queryByRole("navigation", { name: "Household" })).not.toBeInTheDocument();
});

it("says so when a page of the household does not exist", async () => {
  fakeBff({ [`GET /api/households/${apartment.id}`]: Response.json(apartment) });

  renderPage(apartment.id, "nothing");

  expect(await screen.findByText("This page does not exist.")).toBeInTheDocument();
});

it("does not say Saved again after a visit to another tab", async () => {
  fakeBff({
    ...noMembers,
    [`GET /api/households/${apartment.id}`]: Response.json(apartment),
    [`PATCH /api/households/${apartment.id}`]: Response.json({ ...apartment, version: 1 }),
  });
  renderPage(apartment.id);
  await userEvent.click(await screen.findByRole("button", { name: "Save" }));
  expect(await screen.findByText("Saved.")).toBeInTheDocument();

  await userEvent.click(tabs().getByRole("link", { name: "Items" }));
  await userEvent.click(tabs().getByRole("link", { name: "Settings" }));

  expect(await screen.findByRole("button", { name: "Save" })).toBeInTheDocument();
  expect(screen.queryByText("Saved.")).not.toBeInTheDocument();
});

it.each(["items", "items/new", "places"])("marks the tab Items as current on %s", async (page) => {
  fakeBff({
    [`GET /api/households/${apartment.id}`]: Response.json(apartment),
    [`GET /api/households/${apartment.id}/items`]: Response.json([]),
    [`GET /api/households/${apartment.id}/places`]: Response.json([]),
  });
  renderPage(apartment.id, page);
  await screen.findByRole("navigation", { name: "Household" });
  expect(tabs().getByRole("link", { name: "Items" })).toHaveAttribute("aria-current", "page");
  expect(tabs().getByRole("link", { name: "Settings" })).not.toHaveAttribute("aria-current");
});

it("counts in the tab what is to buy, also after a tap on another tab", async () => {
  const path = `/api/households/${apartment.id}`;
  fakeBff({
    [`GET ${path}`]: Response.json(apartment),
    [`GET ${path}/items`]: Response.json([paper]),
    [`GET ${path}/places`]: Response.json([]),
    [`GET ${path}/shopping-list/entries`]: inTurn(
      Response.json([]),
      Response.json([paperToBuy, candles, { ...paperOrdered, id: "e9" }]),
    ),
    [`POST ${path}/changes`]: Response.json(usedPaper, { status: 201 }),
  });
  renderPage(apartment.id, "items");
  const use = await screen.findByRole("button", { name: "Use one Toilet paper" });
  expect(tabs().getByRole("link", { name: "To buy" })).toBeInTheDocument();
  await userEvent.click(use);
  expect(await tabs().findByRole("link", { name: "To buy 2" })).toBeInTheDocument();
});
