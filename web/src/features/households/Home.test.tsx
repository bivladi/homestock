import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import { Home } from "./Home";
import { fakeBff } from "../../testing/testing";

afterEach(() => {
  vi.unstubAllGlobals();
});

function renderHome() {
  render(
    <MemoryRouter>
      <Home />
    </MemoryRouter>,
  );
}

it("shows households with roles", async () => {
  fakeBff({
    "GET /api/households": Response.json([
      { id: "h1", name: "Apartment", role: "OWNER" },
      { id: "h2", name: "Office", role: "VIEWER" },
    ]),
  });

  renderHome();

  const apartment = await screen.findByRole("link", { name: "Apartment" });
  expect(apartment).toHaveAttribute("href", "/households/h1");
  expect(screen.getByRole("link", { name: "Office" })).toHaveAttribute("href", "/households/h2");
  expect(screen.getByText("VIEWER")).toBeInTheDocument();
  expect(screen.queryByRole("textbox", { name: "Name" })).not.toBeInTheDocument();
});

it("sorts households as people do", async () => {
  fakeBff({
    "GET /api/households": Response.json([
      { id: "h1", name: "Zelt", role: "OWNER" },
      { id: "h2", name: "Österreich", role: "OWNER" },
    ]),
  });
  renderHome();
  await screen.findByRole("link", { name: "Zelt" });
  expect(screen.getAllByRole("link").map((link) => link.textContent)).toEqual([
    "Österreich",
    "Zelt",
  ]);
});

it("shows the create form when there are none", async () => {
  fakeBff({ "GET /api/households": Response.json([]) });

  renderHome();

  expect(
    await screen.findByRole("heading", { name: "Create your first household" }),
  ).toBeInTheDocument();
  expect(screen.getByRole("textbox", { name: "Name" })).toBeInTheDocument();
});

it("New opens the create form", async () => {
  fakeBff({
    "GET /api/households": Response.json([{ id: "h1", name: "Apartment", role: "OWNER" }]),
  });
  renderHome();

  await userEvent.click(await screen.findByRole("button", { name: "New" }));

  expect(screen.getByRole("textbox", { name: "Name" })).toBeInTheDocument();
});

it("says so when the list cannot be loaded", async () => {
  fakeBff({ "GET /api/households": new Response(null, { status: 500 }) });

  renderHome();

  expect(await screen.findByRole("alert")).toHaveTextContent(
    "Something went wrong. Try again later.",
  );
});
