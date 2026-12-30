import { focusManager, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import type { Role } from "../../shared/permissions";
import { Queries } from "../../testing/Queries";
import {
  type Answers,
  apartment,
  bathroom,
  fakeBff,
  inTurn,
  kitchen,
  later,
  offline,
  paper,
  problem,
  sentBodies,
} from "../../testing/testing";
import { newQueryClient } from "../../shared/queries";
import { loaded } from "./inventoryCalls";
import { EditItemPage } from "./EditItemPage";

const path = `/api/households/${apartment.id}`;
const item = `${path}/items/${paper.id}`;

afterEach(() => {
  focusManager.setFocused(undefined);
  vi.unstubAllGlobals();
});

function renderPage(answers: Answers = {}, role: Role = "MEMBER") {
  const fetchMock = fakeBff({
    [`GET ${path}/places`]: Response.json([bathroom, kitchen]),
    [`GET ${item}`]: Response.json(paper),
    ...answers,
  });
  render(
    <Queries>
      <MemoryRouter initialEntries={[`/items/${paper.id}/edit`]}>
        <Routes>
          <Route
            path="/items/:itemId/edit"
            element={<EditItemPage household={{ ...apartment, role }} />}
          />
          <Route path={`/households/${apartment.id}/items/${paper.id}`} element={<p>The item</p>} />
        </Routes>
      </MemoryRouter>
    </Queries>,
  );
  return fetchMock;
}

const save = async () => {
  await userEvent.click(screen.getByRole("button", { name: "Save" }));
};

it("sends only what changed, with the version", async () => {
  const fetchMock = renderPage({ [`PATCH ${item}`]: Response.json({ ...paper, version: 1 }) });
  const minimum = await screen.findByRole("textbox", { name: "Minimum" });
  expect(screen.getByRole("heading", { name: "Edit Toilet paper" })).toBeInTheDocument();
  expect(await screen.findByRole("checkbox", { name: "Bathroom" })).toBeChecked();

  await userEvent.clear(minimum);
  await userEvent.type(minimum, "4");
  await userEvent.clear(screen.getByRole("textbox", { name: "Unit, such as rolls" }));
  await save();

  expect(await screen.findByText("The item")).toBeInTheDocument();
  expect(await sentBodies(fetchMock, `PATCH ${item}`)).toEqual([
    { version: 0, minimum: 4, unit: "" },
  ]);
});

it("sends all places when one is added", async () => {
  const fetchMock = renderPage({ [`PATCH ${item}`]: Response.json({ ...paper, version: 1 }) });
  await userEvent.click(await screen.findByRole("checkbox", { name: "Kitchen" }));
  await save();
  expect(await screen.findByText("The item")).toBeInTheDocument();
  expect(await sentBodies(fetchMock, `PATCH ${item}`)).toEqual([
    { version: 0, placeIds: [bathroom.id, kitchen.id] },
  ]);
});

it("says so when somebody else changed the item first", async () => {
  renderPage({ [`PATCH ${item}`]: problem(409, "version-conflict", "Conflict") });
  await userEvent.type(await screen.findByRole("textbox", { name: "Name" }), " soft");
  await save();
  expect(await screen.findByRole("alert")).toHaveTextContent(
    "Someone else changed this first. Reload to see the latest version.",
  );
  expect(screen.getByRole("textbox", { name: "Name" })).toHaveValue("Toilet paper soft");
});

it("does not touch the open form when the person comes back to the browser tab", async () => {
  const changed = { ...paper, name: "Kitchen roll", version: 1 };
  const fetchMock = renderPage({
    [`GET ${item}`]: inTurn(Response.json(paper), Response.json(changed)),
    [`PATCH ${item}`]: problem(409, "version-conflict", "Conflict"),
  });
  const name = await screen.findByRole("textbox", { name: "Name" });
  await userEvent.type(name, " soft");

  act(() => {
    focusManager.setFocused(false);
    focusManager.setFocused(true);
  });
  await new Promise((resolve) => setTimeout(resolve, 20));

  expect(screen.getByRole("textbox", { name: "Name" })).toHaveValue("Toilet paper soft");
  // The change is based on what the person saw, so it must not overwrite the newer one.
  await save();
  expect(await screen.findByRole("alert")).toBeInTheDocument();
  expect(await sentBodies(fetchMock, `PATCH ${item}`)).toEqual([
    { version: 0, name: "Toilet paper soft" },
  ]);
});

it("keeps a place that only an old list of places does not know", async () => {
  const attic = "p3";
  const fetchMock = fakeBff({
    [`GET ${path}/places`]: offline,
    [`GET ${item}`]: Response.json({ ...paper, placeIds: [bathroom.id, attic] }),
    [`PATCH ${item}`]: offline,
  });
  const client = newQueryClient();
  client.setQueryData(loaded.places(apartment.id), [bathroom, kitchen]);
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[`/items/${paper.id}/edit`]}>
        <Routes>
          <Route
            path="/items/:itemId/edit"
            element={<EditItemPage household={{ ...apartment, role: "MEMBER" }} />}
          />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
  await userEvent.type(await screen.findByRole("textbox", { name: "Name" }), " soft");
  await save();
  await screen.findByText(/The server could not be reached.*what was saved/);
  await userEvent.click(screen.getByRole("checkbox", { name: "Kitchen" }));
  await save();

  await waitFor(async () => {
    expect(await sentBodies(fetchMock, `PATCH ${item}`)).toEqual([
      { version: 0, name: "Toilet paper soft" },
      { version: 0, name: "Toilet paper soft", placeIds: [bathroom.id, attic, kitchen.id] },
    ]);
  });
});

it("puts the focus on the field that was refused", async () => {
  renderPage({ [`PATCH ${item}`]: problem(409, "name-taken", "Taken.", "name") });
  const name = await screen.findByRole("textbox", { name: "Name" });
  await userEvent.type(name, " soft");
  await save();
  await waitFor(() => {
    expect(name).toHaveFocus();
  });
  expect(name).toHaveAccessibleDescription("Taken.");

  await userEvent.clear(screen.getByRole("textbox", { name: "Minimum" }));
  await save();
  expect(screen.getByRole("textbox", { name: "Minimum" })).toHaveFocus();
});

it("leaves the focus where the person went while the server was deciding", async () => {
  const deciding = later(problem(409, "name-taken", "Taken.", "name"));
  renderPage({ [`PATCH ${item}`]: deciding.answer });
  const name = await screen.findByRole("textbox", { name: "Name" });
  await userEvent.type(name, " soft");
  await save();
  const unit = screen.getByRole("textbox", { name: "Unit, such as rolls" });
  await userEvent.click(unit);
  deciding.release();
  await waitFor(() => {
    expect(name).toHaveAccessibleDescription("Taken.");
  });
  expect(unit).toHaveFocus();
});

it("leads back to the item without saving", async () => {
  renderPage();
  await screen.findByRole("textbox", { name: "Name" });
  expect(screen.getByRole("link", { name: "Toilet paper" })).toHaveAttribute(
    "href",
    `/households/${apartment.id}/items/${paper.id}`,
  );
});

it("starts from the item as it is now, not from an older copy", async () => {
  const fresh = later(Response.json({ ...paper, name: "Kitchen roll", version: 3 }));
  const fetchMock = fakeBff({
    [`GET ${path}/places`]: Response.json([bathroom, kitchen]),
    [`GET ${item}`]: fresh.answer,
    [`PATCH ${item}`]: Response.json({ ...paper, version: 4 }),
  });
  const client = newQueryClient();
  client.setQueryData(loaded.item(apartment.id, paper.id), paper);
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[`/items/${paper.id}/edit`]}>
        <Routes>
          <Route
            path="/items/:itemId/edit"
            element={<EditItemPage household={{ ...apartment, role: "MEMBER" }} />}
          />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
  await waitFor(() => {
    expect(fetchMock).toHaveBeenCalled();
  });
  expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
  fresh.release();
  const name = await screen.findByRole("textbox", { name: "Name" });
  expect(name).toHaveValue("Kitchen roll");
  await userEvent.type(name, "s");
  await save();
  await waitFor(async () => {
    expect(await sentBodies(fetchMock, `PATCH ${item}`)).toEqual([
      { version: 3, name: "Kitchen rolls" },
    ]);
  });
});

it("tells a viewer that their role does not allow it", async () => {
  renderPage({}, "VIEWER");
  expect(await screen.findByText("Your role does not allow this.")).toBeInTheDocument();
  expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
});
