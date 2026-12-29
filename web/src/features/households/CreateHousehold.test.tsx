import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import { CreateHousehold } from "./CreateHousehold";
import { apartment, fakeBff, problem, sentBodies } from "../../testing/testing";

afterEach(() => {
  vi.unstubAllGlobals();
});

function renderForm() {
  render(
    <MemoryRouter initialEntries={["/"]}>
      <Routes>
        <Route path="/" element={<CreateHousehold />} />
        <Route path="/households/:id" element={<p>Household page</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

it("presets the timezone from the browser and the currency to EUR", () => {
  fakeBff({});
  renderForm();

  expect(screen.getByRole("combobox", { name: "Timezone" })).toHaveValue(
    Intl.DateTimeFormat().resolvedOptions().timeZone,
  );
  expect(screen.getByRole("combobox", { name: "Currency" })).toHaveValue("EUR");
});

it("refuses a blank name before sending", async () => {
  const fetchMock = fakeBff({});
  renderForm();

  await userEvent.type(screen.getByRole("textbox", { name: "Name" }), "   ");
  await userEvent.click(screen.getByRole("button", { name: "Create" }));

  expect(screen.getByText("Enter a name.")).toBeInTheDocument();
  expect(screen.getByRole("textbox", { name: "Name" })).toHaveFocus();
  expect(fetchMock).not.toHaveBeenCalled();
});

it("refuses a name longer than 80 characters before sending, counting emoji as one", async () => {
  const fetchMock = fakeBff({ "POST /api/households": Response.json(apartment, { status: 201 }) });
  renderForm();
  const name = screen.getByRole("textbox", { name: "Name" });

  await userEvent.type(name, "a".repeat(81));
  await userEvent.click(screen.getByRole("button", { name: "Create" }));

  expect(screen.getByText("The name must have 1 to 80 characters.")).toBeInTheDocument();
  expect(fetchMock).not.toHaveBeenCalled();

  await userEvent.clear(name);
  await userEvent.click(name);
  await userEvent.paste("👨‍👩‍👧".repeat(80));
  await userEvent.click(screen.getByRole("button", { name: "Create" }));

  expect(await screen.findByText("Household page")).toBeInTheDocument();
});

it("shows the server's message for a field", async () => {
  fakeBff({
    "POST /api/households": problem(
      400,
      "invalid-household",
      "This timezone is not known.",
      "timezone",
    ),
  });
  renderForm();

  await userEvent.type(screen.getByRole("textbox", { name: "Name" }), "Home");
  await userEvent.click(screen.getByRole("button", { name: "Create" }));

  const timezone = screen.getByRole("combobox", { name: "Timezone" });
  expect(await screen.findByText("This timezone is not known.")).toBeInTheDocument();
  expect(timezone).toHaveAttribute("aria-invalid", "true");
});

it("opens the new household", async () => {
  const fetchMock = fakeBff({ "POST /api/households": Response.json(apartment, { status: 201 }) });
  renderForm();

  await userEvent.type(screen.getByRole("textbox", { name: "Name" }), " Apartment ");
  await userEvent.selectOptions(screen.getByRole("combobox", { name: "Currency" }), "CHF");
  await userEvent.click(screen.getByRole("button", { name: "Create" }));

  expect(await screen.findByText("Household page")).toBeInTheDocument();
  expect(await sentBodies(fetchMock, "POST /api/households")).toEqual([
    {
      name: "Apartment",
      timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      currency: "CHF",
    },
  ]);
});
