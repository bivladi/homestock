import { render, screen } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import { HouseholdPage } from "./HouseholdPage";
import { apartment, fakeBff, problem } from "./testing";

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
