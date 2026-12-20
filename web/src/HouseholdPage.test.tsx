import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import { HouseholdPage } from "./HouseholdPage";
import { apartment, fakeBff, problem, sentBodies } from "./testing";

afterEach(() => {
  vi.unstubAllGlobals();
});

function renderPage(id: string) {
  render(
    <MemoryRouter initialEntries={[`/households/${id}`]}>
      <Routes>
        <Route path="/households/:id" element={<HouseholdPage />} />
      </Routes>
    </MemoryRouter>,
  );
}

it("shows the details and the caller's own role", async () => {
  fakeBff({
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
  fakeBff({ [`GET /api/households/${apartment.id}`]: Response.json({ ...apartment, role }) });

  renderPage(apartment.id);

  expect(await screen.findByRole("heading", { name: "Apartment" })).toBeInTheDocument();
  expect(screen.queryByRole("heading", { name: "Settings" })).not.toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Save" })).not.toBeInTheDocument();
});

it.each(["ADMIN", "OWNER"])("lets an %s save changes", async (role) => {
  const changed = { ...apartment, role, name: "Flat", currency: "CHF", version: 1 };
  const fetchMock = fakeBff({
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
