import { focusManager } from "@tanstack/react-query";
import { act, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import { Home } from "./Home";
import { Queries } from "../../testing/Queries";
import { fakeBff, inTurn } from "../../testing/testing";

afterEach(() => {
  focusManager.setFocused(undefined);
  vi.unstubAllGlobals();
});

function renderHome() {
  render(
    <Queries>
      <MemoryRouter>
        <Home />
      </MemoryRouter>
    </Queries>,
  );
}

it("shows households with roles", async () => {
  fakeBff({
    "GET /api/households": Response.json([
      { id: "h1", name: "Apartment", role: "OWNER", toBuy: 0 },
      { id: "h2", name: "Office", role: "VIEWER", toBuy: 0 },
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
      { id: "h1", name: "Zelt", role: "OWNER", toBuy: 0 },
      { id: "h2", name: "Österreich", role: "OWNER", toBuy: 0 },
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
    "GET /api/households": Response.json([
      { id: "h1", name: "Apartment", role: "OWNER", toBuy: 0 },
    ]),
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

it("says how much there is to buy, also after coming back to the browser tab", async () => {
  const homes = (toBuy: number) =>
    Response.json([
      { id: "h1", name: "Apartment", role: "OWNER", toBuy },
      { id: "h2", name: "Office", role: "OWNER", toBuy: 0 },
    ]);
  fakeBff({ "GET /api/households": inTurn(homes(3), homes(4)) });
  renderHome();
  expect(await screen.findByText("3 to buy")).toBeInTheDocument();
  expect(screen.queryByText("0 to buy")).not.toBeInTheDocument();
  act(() => {
    focusManager.setFocused(false);
    focusManager.setFocused(true);
  });
  expect(await screen.findByText("4 to buy")).toBeInTheDocument();
});
