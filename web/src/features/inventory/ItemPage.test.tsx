import { focusManager } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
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
  paperOrdered,
  paperToBuy,
  problem,
  sentBodies,
  sentHeaders,
  undonePaper,
  usedPaper,
} from "../../testing/testing";
import { ItemPage } from "./ItemPage";

const path = `/api/households/${apartment.id}`;
const item = `${path}/items/${paper.id}`;
const LIST = `${path}/shopping-list/entries`;

afterEach(() => {
  focusManager.setFocused(undefined);
  vi.unstubAllGlobals();
});

function renderPage(answers: Answers = {}, role: Role = "MEMBER") {
  const fetchMock = fakeBff({
    [`GET ${path}/places`]: Response.json([bathroom, kitchen]),
    [`GET ${item}`]: Response.json(paper),
    [`GET ${path}/changes`]: page([]),
    [`GET ${LIST}`]: Response.json([]),
    ...answers,
  });
  render(
    <Queries>
      <MemoryRouter initialEntries={[`/items/${paper.id}`]}>
        <Routes>
          <Route path="/items/:itemId" element={<ItemPage household={{ ...apartment, role }} />} />
          <Route path={`/households/${apartment.id}/items`} element={<p>The list</p>} />
        </Routes>
      </MemoryRouter>
    </Queries>,
  );
  return fetchMock;
}

const page = (changes: object[]) => Response.json({ changes, more: false });
const save = async () => {
  await userEvent.click(screen.getByRole("button", { name: "Save" }));
};

it("asks before it removes the item, and goes back to the list", async () => {
  const fetchMock = renderPage({ [`DELETE ${item}`]: new Response(null, { status: 204 }) });
  const remove = await screen.findByRole("button", { name: "Remove item" });
  await userEvent.click(remove);
  expect(screen.getByRole("group", { name: "Remove Toilet paper?" })).toBeInTheDocument();
  await userEvent.click(screen.getByRole("button", { name: "Cancel" }));
  expect(screen.getByRole("button", { name: "Remove item" })).toHaveFocus();
  expect(sentHeaders(fetchMock, `DELETE ${item}`, "Accept")).toHaveLength(0);

  await userEvent.click(screen.getByRole("button", { name: "Remove item" }));
  await userEvent.click(screen.getByRole("button", { name: "Remove" }));
  expect(await screen.findByText("The list")).toBeInTheDocument();
});

it("says so when removing fails", async () => {
  renderPage({ [`DELETE ${item}`]: offline });
  await userEvent.click(await screen.findByRole("button", { name: "Remove item" }));
  await userEvent.click(screen.getByRole("button", { name: "Remove" }));
  expect(await screen.findByRole("alert")).toHaveTextContent("The server could not be reached.");
  await waitFor(() => {
    expect(screen.getByRole("button", { name: "Remove item" })).toBeEnabled();
  });
});

it("says so when the item is gone", async () => {
  renderPage({ [`GET ${item}`]: problem(404, "item-not-found", "Gone") });
  expect(await screen.findByRole("alert")).toHaveTextContent("This item no longer exists.");
  expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
  expect(screen.getByRole("link", { name: "Items" })).toBeInTheDocument();
});

it("shows a viewer the item without any control", async () => {
  renderPage({}, "VIEWER");
  expect(await screen.findByText("8 rolls")).toBeInTheDocument();
  expect(await screen.findByText("Bathroom")).toBeInTheDocument();
  expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
  expect(screen.queryByRole("button")).not.toBeInTheDocument();
  expect(screen.queryByRole("link", { name: "Edit" })).not.toBeInTheDocument();
});

it("tells a viewer that the places are loading, not that there are none", async () => {
  const loading = later(Response.json([bathroom, kitchen]));
  renderPage({ [`GET ${path}/places`]: loading.answer }, "VIEWER");
  await screen.findByText("8 rolls");
  expect(screen.getByText("Loading…", { selector: "dd" })).toBeInTheDocument();
  expect(screen.queryByText("none")).not.toBeInTheDocument();
  loading.release();
  expect(await screen.findByText("Bathroom")).toBeInTheDocument();
});

it("tells a viewer that the places could not be loaded", async () => {
  renderPage({ [`GET ${path}/places`]: offline }, "VIEWER");
  expect(await screen.findByRole("alert")).toHaveTextContent("The server could not be reached.");
  expect(screen.queryByText("none")).not.toBeInTheDocument();
});

it("tells a viewer when an item has no place", async () => {
  renderPage({ [`GET ${item}`]: Response.json({ ...paper, placeIds: [] }) }, "VIEWER");
  expect(await screen.findByText("none")).toBeInTheDocument();
});

it("shows everyone the details and what happened to this item last", async () => {
  const fetchMock = renderPage({ [`GET ${path}/changes`]: page([usedPaper]) }, "VIEWER");
  expect(await screen.findByText("Anna Adams used 1 Toilet paper, 7 left")).toBeInTheDocument();
  expect(screen.getByText("Minimum")).toBeInTheDocument();
  const asked = fetchMock.mock.calls.map(([input]) =>
    input instanceof Request ? new URL(input.url).search : "",
  );
  expect(asked).toContain(`?itemId=${paper.id}`);
});

it("uses one, and takes it back in the list of changes", async () => {
  const fetchMock = renderPage({
    [`GET ${item}`]: inTurn(
      Response.json(paper),
      Response.json({ ...paper, amount: 7 }),
      Response.json(paper),
    ),
    [`GET ${path}/changes`]: inTurn(page([]), page([usedPaper]), page([undonePaper])),
    [`POST ${path}/changes`]: inTurn(
      Response.json(usedPaper, { status: 201 }),
      Response.json(undonePaper, { status: 201 }),
    ),
  });
  await userEvent.click(await screen.findByRole("button", { name: "Use one Toilet paper" }));
  expect(await screen.findByText("7 rolls")).toBeInTheDocument();
  // One button for it, not one more in the message.
  await userEvent.click(await screen.findByRole("button", { name: /^Undo/ }));
  expect(await screen.findByText("8 rolls")).toBeInTheDocument();
  expect(await sentBodies(fetchMock, `POST ${path}/changes`)).toHaveLength(2);
});

it("corrects the amount", async () => {
  const fetchMock = renderPage({
    [`GET ${item}`]: inTurn(Response.json(paper), Response.json({ ...paper, amount: 5 })),
    [`GET ${path}/changes`]: inTurn(
      page([]),
      page([{ ...usedPaper, type: "CORRECTED", amountDifference: -3, amountAfter: 5 }]),
    ),
    [`PATCH ${item}`]: Response.json({ ...paper, amount: 5 }),
  });
  await userEvent.click(await screen.findByRole("button", { name: "Correct" }));
  const amount = screen.getByRole("textbox", { name: "Amount" });
  expect(amount).toHaveValue("8");
  expect(amount).toHaveFocus();

  await userEvent.clear(amount);
  await userEvent.type(amount, "2,5");
  await save();
  expect(amount).toHaveAccessibleDescription("Enter a whole number from 0 to 9999.");
  expect(amount).toHaveFocus();

  await userEvent.clear(amount);
  await userEvent.type(amount, "5");
  await save();
  expect(await screen.findByText("5 rolls")).toBeInTheDocument();
  expect(await screen.findByText(/corrected Toilet paper from 8 to 5/)).toBeInTheDocument();
  expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Correct" })).toHaveFocus();
  expect(await sentBodies(fetchMock, `PATCH ${item}`)).toEqual([{ version: 0, amount: 5 }]);
});

it("sends an amount that looks the same, because the page may be old", async () => {
  const fetchMock = renderPage({ [`PATCH ${item}`]: Response.json(paper) });
  await userEvent.click(await screen.findByRole("button", { name: "Correct" }));
  await save();
  await waitFor(() => {
    expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
  });
  expect(await sentBodies(fetchMock, `PATCH ${item}`)).toEqual([{ version: 0, amount: 8 }]);
});

it("stops and starts counting", async () => {
  const notCounted: Partial<typeof paper> = { ...paper };
  delete notCounted.amount;
  const fetchMock = renderPage({
    [`GET ${item}`]: inTurn(
      Response.json(paper),
      Response.json(notCounted),
      Response.json({ ...paper, amount: 3 }),
    ),
    [`PATCH ${item}`]: inTurn(Response.json(notCounted), Response.json({ ...paper, amount: 3 })),
  });
  await userEvent.click(await screen.findByRole("button", { name: "Correct" }));
  await userEvent.click(screen.getByRole("checkbox", { name: "Count this item" }));
  expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
  await save();
  expect(await screen.findByText("not counted")).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: /^Use one/ })).not.toBeInTheDocument();

  await userEvent.click(screen.getByRole("button", { name: "Correct" }));
  expect(screen.getByRole("checkbox", { name: "Count this item" })).not.toBeChecked();
  await userEvent.click(screen.getByRole("checkbox", { name: "Count this item" }));
  await userEvent.type(screen.getByRole("textbox", { name: "Amount" }), "3");
  await save();
  expect(await screen.findByText("3 rolls")).toBeInTheDocument();
  expect(await sentBodies(fetchMock, `PATCH ${item}`)).toEqual([
    { version: 0, counted: false },
    { version: 0, amount: 3 },
  ]);
});

it("closes the correction without sending it", async () => {
  const fetchMock = renderPage();
  await userEvent.click(await screen.findByRole("button", { name: "Correct" }));
  await userEvent.click(screen.getByRole("button", { name: "Cancel" }));
  expect(screen.getByRole("button", { name: "Correct" })).toHaveFocus();
  expect(await sentBodies(fetchMock, `PATCH ${item}`)).toEqual([]);
});

it("lets a person correct again after somebody else changed the item", async () => {
  const fetchMock = renderPage({
    [`GET ${item}`]: inTurn(Response.json(paper), Response.json({ ...paper, version: 1 })),
    [`PATCH ${item}`]: inTurn(
      problem(409, "version-conflict", "Conflict"),
      Response.json({ ...paper, version: 1 }),
    ),
  });
  await userEvent.click(await screen.findByRole("button", { name: "Correct" }));
  await save();
  expect(await screen.findByRole("alert")).toHaveTextContent("Someone else changed this first.");
  await save();
  await waitFor(() => {
    expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
  });
  expect(await sentBodies(fetchMock, `PATCH ${item}`)).toEqual([
    { version: 0, amount: 8 },
    { version: 1, amount: 8 },
  ]);
});

it("marks the item as running low and takes the mark away", async () => {
  const marked = { ...paper, low: true, runningLow: true, version: 1 };
  const fetchMock = renderPage({
    [`GET ${item}`]: inTurn(
      Response.json(paper),
      Response.json(marked),
      Response.json({ ...paper, version: 2 }),
    ),
    [`PATCH ${item}`]: inTurn(Response.json(marked), Response.json({ ...paper, version: 2 })),
  });
  await userEvent.click(await screen.findByRole("button", { name: "Running low" }));
  await userEvent.click(await screen.findByRole("button", { name: "Not running low" }));
  expect(await screen.findByRole("button", { name: "Running low" })).toHaveFocus();
  expect(await sentBodies(fetchMock, `PATCH ${item}`)).toEqual([
    { version: 0, runningLow: true },
    { version: 1, runningLow: false },
  ]);
});

it("says so when marking fails, and sends one request for a double click", async () => {
  const refusal = later(problem(409, "version-conflict", "Conflict"));
  const fetchMock = renderPage({ [`PATCH ${item}`]: refusal.answer });
  await userEvent.dblClick(await screen.findByRole("button", { name: "Running low" }));
  refusal.release();
  expect(await screen.findByRole("alert")).toHaveTextContent("Someone else changed this first.");
  expect(await sentBodies(fetchMock, `PATCH ${item}`)).toHaveLength(1);
});

it("leads to the form", async () => {
  renderPage();
  expect(await screen.findByRole("link", { name: "Edit" })).toHaveAttribute(
    "href",
    `/households/${apartment.id}/items/${paper.id}/edit`,
  );
});

it("counts a new tap on this page after the amount was corrected back", async () => {
  const fetchMock = renderPage({
    [`GET ${item}`]: inTurn(
      Response.json(paper),
      Response.json({ ...paper, amount: 7 }),
      Response.json(paper),
    ),
    [`PATCH ${item}`]: Response.json(paper),
    [`POST ${path}/changes`]: inTurn(offline, Response.json(usedPaper, { status: 201 })),
  });
  await userEvent.click(await screen.findByRole("button", { name: "Use one Toilet paper" }));
  await screen.findByText("7 rolls");
  await userEvent.click(screen.getByRole("button", { name: "Correct" }));
  await userEvent.clear(screen.getByRole("textbox", { name: "Amount" }));
  await userEvent.type(screen.getByRole("textbox", { name: "Amount" }), "8");
  await save();
  await screen.findByText("8 rolls");
  await userEvent.click(screen.getByRole("button", { name: "Use one Toilet paper" }));
  await waitFor(() => {
    expect(sentHeaders(fetchMock, `POST ${path}/changes`, "Idempotency-Key")).toHaveLength(2);
  });
  const [lost, next] = sentHeaders(fetchMock, `POST ${path}/changes`, "Idempotency-Key");
  expect(next).not.toBe(lost);
});

it("puts the item on the list, and then says that it is there", async () => {
  const added = { ...paperToBuy, low: false, addedBy: "Anna", removable: true };
  const fetchMock = renderPage({
    [`GET ${LIST}`]: inTurn(Response.json([]), Response.json([added])),
    [`POST ${LIST}`]: Response.json(added, { status: 201 }),
  });
  await userEvent.click(await screen.findByRole("button", { name: "Add to list" }));
  const link = await screen.findByRole("link", { name: "To buy" });
  expect(link).toHaveAttribute("href", `/households/${apartment.id}/to-buy`);
  expect(link).toHaveFocus();
  expect(screen.queryByRole("button", { name: "Add to list" })).not.toBeInTheDocument();
  expect(await sentBodies(fetchMock, `POST ${LIST}`)).toEqual([{ itemId: paper.id }]);
});

it("says so when it cannot be put on the list", async () => {
  renderPage({ [`POST ${LIST}`]: problem(409, "too-many-entries", "Full") });
  await userEvent.click(await screen.findByRole("button", { name: "Add to list" }));
  expect(await screen.findByRole("alert")).toHaveTextContent("People can add 200 things");
});

it("shows also a viewer that the item is on its way", async () => {
  const today = new Date().toISOString();
  renderPage({ [`GET ${LIST}`]: Response.json([{ ...paperOrdered, orderedAt: today }]) }, "VIEWER");
  expect(
    await screen.findByRole("link", { name: "On its way: 8, ordered by Anna Adams, today" }),
  ).toBeInTheDocument();
});

it("warns that an item on the list disappears from there too", async () => {
  renderPage({ [`GET ${LIST}`]: Response.json([paperToBuy]) });
  await screen.findByRole("link", { name: "To buy" });
  await userEvent.click(screen.getByRole("button", { name: "Remove item" }));
  expect(
    screen.getByRole("group", { name: "Remove Toilet paper? It also disappears from the list." }),
  ).toBeInTheDocument();
});
