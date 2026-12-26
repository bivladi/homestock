import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Link, MemoryRouter, Route, Routes } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import { HouseholdPage } from "./HouseholdPage";
import {
  anna,
  apartment,
  fakeBff,
  later,
  offline,
  problem,
  sentBodies,
} from "../../testing/testing";

const noMembers = {
  [`GET /api/households/${apartment.id}/members`]: Response.json([]),
  [`GET /api/households/${apartment.id}/invitations`]: Response.json([]),
};

afterEach(() => {
  vi.unstubAllGlobals();
});

function renderPage(id: string) {
  render(
    <MemoryRouter initialEntries={[`/households/${id}`]}>
      <Routes>
        <Route path="/households/:id" element={<HouseholdPage me={anna} />} />
      </Routes>
    </MemoryRouter>,
  );
}

it("shows the details and the caller's own role", async () => {
  fakeBff({
    ...noMembers,
    [`GET /api/households/${apartment.id}`]: Response.json({ ...apartment, role: "VIEWER" }),
  });

  renderPage(apartment.id);

  expect(await screen.findByRole("heading", { name: "Apartment" })).toBeInTheDocument();
  expect(screen.getByText("Your role: VIEWER")).toBeInTheDocument();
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
    "Someone else changed this household. Reload to see the latest version.",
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
    <MemoryRouter initialEntries={[`/households/${apartment.id}`]}>
      <Link to={`/households/${office.id}`}>Office</Link>
      <Routes>
        <Route path="/households/:id" element={<HouseholdPage me={anna} />} />
      </Routes>
    </MemoryRouter>,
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
