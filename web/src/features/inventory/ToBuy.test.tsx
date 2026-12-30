import { focusManager } from "@tanstack/react-query";
import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import type { Role } from "../../shared/permissions";
import { Queries } from "../../testing/Queries";
import {
  type Answers,
  apartment,
  candles,
  fakeBff,
  inTurn,
  later,
  offline,
  oilToBuy,
  paper,
  paperArrived,
  paperOrdered,
  paperToBuy,
  problem,
  sentBodies,
  sentHeaders,
  soap,
  undonePaper,
} from "../../testing/testing";
import { ToBuy } from "./ToBuy";

const path = `/api/households/${apartment.id}`;
const LIST = `${path}/shopping-list/entries`;
const patchOf = (entry: { id: string }) => `PATCH ${LIST}/${entry.id}`;
const soapOrdered = {
  ...paperOrdered,
  id: "e5",
  itemId: soap.id,
  name: "Dish soap",
  quantity: 2,
  suggestedQuantity: 2,
  orderedAt: "2026-12-28T10:00:00Z",
};
const list = (...entries: object[]) => Response.json(entries);

afterEach(() => {
  focusManager.setFocused(undefined);
  vi.unstubAllGlobals();
});

function renderList(answers: Answers = {}, role: Role = "MEMBER") {
  const fetchMock = fakeBff({
    [`GET ${path}/items`]: Response.json([paper, soap]),
    [`GET ${LIST}`]: list(paperToBuy, oilToBuy, candles),
    ...answers,
  });
  render(
    <Queries>
      <MemoryRouter>
        <ToBuy household={{ ...apartment, role }} />
      </MemoryRouter>
    </Queries>,
  );
  return fetchMock;
}

const tap = async (name: string) => {
  await userEvent.click(await screen.findByRole("button", { name }));
};
const names = (region: string) =>
  within(screen.getByRole("list", { name: region }))
    .getAllByRole("listitem")
    .map((row) => row.querySelector(".name")?.textContent);
const comeBack = () => {
  act(() => {
    focusManager.setFocused(false);
    focusManager.setFocused(true);
  });
};
const field = () => screen.getByRole("textbox", { name: "Add to the list" });

it("shows what is to buy by name, and what is on its way by age", async () => {
  renderList({ [`GET ${LIST}`]: list(paperToBuy, oilToBuy, candles, paperOrdered, soapOrdered) });
  expect(await screen.findByRole("heading", { name: "On its way" })).toBeInTheDocument();
  expect(names("To buy")).toEqual(["Birthday candles", "Olive oil", "Toilet paper"]);
  expect(names("On its way")).toEqual(["Dish soap", "Toilet paper"]);
  expect(screen.getByText("added by Ben Brown")).toBeInTheDocument();
  expect(screen.getByRole("link", { name: "Olive oil" })).toHaveAttribute(
    "href",
    `/households/${apartment.id}/items/i4`,
  );
  expect(screen.queryByRole("link", { name: "Birthday candles" })).not.toBeInTheDocument();
});

it("says so when there is nothing, while it loads, and when that failed", async () => {
  const loading = later(list());
  renderList({ [`GET ${LIST}`]: inTurn(loading.answer, offline) });
  expect(await screen.findByText("Loading…")).toBeInTheDocument();
  loading.release();
  expect(await screen.findByText("Nothing to buy.")).toBeInTheDocument();
  expect(screen.queryByRole("heading", { name: "On its way" })).not.toBeInTheDocument();
  comeBack();
  expect(await screen.findByRole("alert")).toHaveTextContent("The server could not be reached.");
});

it("shows a viewer both parts, and no control", async () => {
  renderList({ [`GET ${LIST}`]: list(candles, paperOrdered) }, "VIEWER");
  await screen.findByRole("heading", { name: "On its way" });
  expect(screen.queryByRole("button")).not.toBeInTheDocument();
  expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
});

// Adding

it("offers items for a part of a name, and adds the chosen one", async () => {
  const tea = { ...paper, id: "i9", name: "Tea" };
  const added = { ...paperToBuy, id: "e9", itemId: "i9", name: "Tea", low: false, addedBy: "Anna" };
  const many = ["a", "b", "c", "d", "e", "f"].map((id) => ({ ...paper, id, name: `Tee ${id}` }));
  const fetchMock = renderList({
    [`GET ${path}/items`]: Response.json([...many, tea]),
    [`GET ${LIST}`]: inTurn(list(), list(added)),
    [`POST ${LIST}`]: Response.json(added, { status: 201 }),
  });
  await screen.findByText("Nothing to buy.");
  await userEvent.type(field(), "te");
  const offered = await screen.findByRole("list", { name: "Items with this name" });
  expect(within(offered).getAllByRole("button")).toHaveLength(5);
  await tap("Tea");
  expect(await screen.findByRole("link", { name: "Tea" })).toBeInTheDocument();
  expect(await sentBodies(fetchMock, `POST ${LIST}`)).toEqual([{ itemId: "i9" }]);
  expect(field()).toHaveValue("");
  expect(field()).toHaveFocus();
  expect(screen.getByRole("status")).toHaveTextContent("Added Tea.");
});

it("knows an item by its whole name, and anything else is a text", async () => {
  const fetchMock = renderList({
    [`GET ${LIST}`]: list(),
    [`POST ${LIST}`]: inTurn(
      Response.json(paperToBuy, { status: 201 }),
      Response.json(candles, { status: 201 }),
    ),
  });
  await screen.findByText("Nothing to buy.");
  await userEvent.type(field(), " toilet  PAPER{Enter}");
  await waitFor(() => {
    expect(field()).toHaveValue("");
  });
  await userEvent.type(field(), "Birthday candles{Enter}");
  await waitFor(() => {
    expect(field()).toHaveValue("");
  });
  expect(await sentBodies(fetchMock, `POST ${LIST}`)).toEqual([
    { itemId: paper.id },
    { text: "Birthday candles" },
  ]);
});

it("does not take an item for a text while the items load", async () => {
  const items = later(Response.json([paper]));
  const fetchMock = renderList({
    [`GET ${path}/items`]: items.answer,
    [`GET ${LIST}`]: list(),
    [`POST ${LIST}`]: Response.json(paperToBuy, { status: 201 }),
  });
  await screen.findByText("Nothing to buy.");
  await userEvent.type(field(), "Toilet paper{Enter}");
  items.release();
  await waitFor(async () => {
    expect(await sentBodies(fetchMock, `POST ${LIST}`)).toEqual([{ itemId: paper.id }]);
  });
});

it("says so when the item is on the list, and sends nothing", async () => {
  const fetchMock = renderList();
  await screen.findByText("added by Ben Brown");
  await userEvent.type(field(), "toilet paper{Enter}");
  expect(await screen.findByText("Toilet paper is already on the list.")).toBeInTheDocument();
  expect(field()).toHaveAttribute("aria-invalid", "true");
  expect(await sentBodies(fetchMock, `POST ${LIST}`)).toEqual([]);
});

it("repeats with the same key after no answer, and shows what the server refuses", async () => {
  const fetchMock = renderList({
    [`POST ${LIST}`]: inTurn(
      offline,
      Response.json(candles, { status: 201 }),
      problem(400, "invalid-entry", "The text must be a single line of text.", "text"),
    ),
  });
  await screen.findByText("added by Ben Brown");
  await userEvent.type(field(), "Tea{Enter}");
  expect(await screen.findByText(/Check your connection and try again/)).toBeInTheDocument();
  expect(field()).toHaveValue("Tea");
  await tap("Add");
  await waitFor(() => {
    expect(field()).toHaveValue("");
  });
  await userEvent.type(field(), "Tea{Enter}");
  expect(await screen.findByText("The text must be a single line of text.")).toBeInTheDocument();
  const [first, second, third] = sentHeaders(fetchMock, `POST ${LIST}`, "Idempotency-Key");
  expect(second).toBe(first);
  expect(third).not.toBe(first);
});

it("removes what is not needed, and only that", async () => {
  renderList({
    [`GET ${LIST}`]: inTurn(list(paperToBuy, candles), list(paperToBuy)),
    [`DELETE ${LIST}/e3`]: new Response(null, { status: 204 }),
  });
  await screen.findByText("Birthday candles");
  expect(screen.queryByRole("button", { name: "Remove Toilet paper" })).not.toBeInTheDocument();
  await tap("Remove Birthday candles");
  await waitFor(() => {
    expect(screen.queryByText("Birthday candles")).not.toBeInTheDocument();
  });
  expect(field()).toHaveFocus();
});

// Ordering, buying and arriving

it("asks how many of a counted item, and orders them", async () => {
  const fetchMock = renderList({
    [`GET ${LIST}`]: inTurn(list(paperToBuy, oilToBuy), list(paperOrdered, oilToBuy)),
    [patchOf(paperToBuy)]: Response.json(paperOrdered),
  });
  await tap("Ordered: Toilet paper");
  const many = screen.getByRole("textbox", { name: "How many?" });
  expect(many).toHaveFocus();
  expect(many).toHaveValue("1");
  // Selected, so typing replaces it.
  await userEvent.keyboard("8");
  expect(many).toHaveValue("8");
  await tap("Ordered");
  expect(await screen.findByText(/^8, ordered by Anna Adams/)).toBeInTheDocument();
  expect(await sentBodies(fetchMock, patchOf(paperToBuy))).toEqual([
    { version: 0, status: "ORDERED", quantity: 8 },
  ]);
  expect(screen.getByRole("status")).toHaveTextContent("Ordered 8 Toilet paper.");
  expect(screen.queryByRole("textbox", { name: "How many?" })).not.toBeInTheDocument();
  await waitFor(() => {
    expect(screen.getByRole("heading", { name: "To buy" })).toHaveFocus();
  });
});

it("opens one field at a time, and Cancel leads back to the button", async () => {
  renderList({ [`GET ${LIST}`]: list(paperToBuy, soapOrdered) });
  await tap("Bought: Toilet paper");
  await tap("Arrived: Dish soap");
  expect(screen.getAllByRole("textbox", { name: "How many?" })).toHaveLength(1);
  await tap("Cancel");
  expect(screen.getByRole("button", { name: "Arrived: Dish soap" })).toHaveFocus();
});

it.each(["0", "10000", "2,5", ""])("refuses %j next to the field", async (typed) => {
  const fetchMock = renderList();
  await tap("Bought: Toilet paper");
  const many = screen.getByRole("textbox", { name: "How many?" });
  await userEvent.clear(many);
  if (typed !== "") await userEvent.type(many, typed);
  await tap("Bought");
  expect(screen.getByText("Enter a whole number from 1 to 9999.")).toBeInTheDocument();
  expect(many).toHaveAttribute("aria-invalid", "true");
  expect(many).toHaveFocus();
  expect(await sentBodies(fetchMock, patchOf(paperToBuy))).toEqual([]);
});

it("shows next to the field what the server says about the number", async () => {
  renderList({
    [patchOf(paperToBuy)]: problem(400, "invalid-entry", "There can be 9999 at most.", "quantity"),
  });
  await tap("Bought: Toilet paper");
  await tap("Bought");
  expect(await screen.findByText("There can be 9999 at most.")).toBeInTheDocument();
  expect(screen.getByRole("textbox", { name: "How many?" })).toHaveFocus();
});

it("needs one tap for what is not counted, and for a text", async () => {
  const fetchMock = renderList({
    [`GET ${LIST}`]: inTurn(list(oilToBuy, candles), list(candles), list()),
    [patchOf(oilToBuy)]: Response.json({ ...oilToBuy, status: "DONE", changeId: "c9" }),
    [patchOf(candles)]: Response.json({ ...candles, status: "DONE" }),
  });
  await tap("Bought: Olive oil");
  expect(await screen.findByText("Bought Olive oil.")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Undo" })).toBeInTheDocument();
  await tap("Bought: Birthday candles");
  expect(await screen.findByText("Bought Birthday candles.")).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Undo" })).not.toBeInTheDocument();
  expect(await sentBodies(fetchMock, patchOf(candles))).toEqual([{ version: 0, status: "DONE" }]);
});

it("lets an order arrive, and takes that back", async () => {
  const fetchMock = renderList({
    [`GET ${LIST}`]: inTurn(list(paperOrdered), list(), list({ ...paperOrdered, version: 3 })),
    [patchOf(paperOrdered)]: Response.json(paperArrived),
    [`POST ${path}/changes`]: Response.json(undonePaper, { status: 201 }),
  });
  await tap("Arrived: Toilet paper");
  await tap("Arrived");
  expect(await screen.findByText("8 Toilet paper arrived, 9 left.")).toBeInTheDocument();
  await tap("Undo");
  expect(await screen.findByRole("button", { name: "Arrived: Toilet paper" })).toBeInTheDocument();
  expect(await sentBodies(fetchMock, `POST ${path}/changes`)).toEqual([
    { type: "UNDO", changeId: "c8" },
  ]);
});

it("says how many were bought", async () => {
  renderList({ [patchOf(paperToBuy)]: Response.json({ ...paperArrived, version: 1 }) });
  await tap("Bought: Toilet paper");
  await userEvent.keyboard("8{Enter}");
  expect(await screen.findByText("Bought 8 Toilet paper, 9 left.")).toBeInTheDocument();
});

it("puts an order back with one tap", async () => {
  const fetchMock = renderList({
    [`GET ${LIST}`]: inTurn(list(paperOrdered), list({ ...paperToBuy, version: 2 })),
    [patchOf(paperOrdered)]: Response.json({ ...paperToBuy, version: 2 }),
  });
  await tap("Put back: Toilet paper");
  expect(await screen.findByRole("button", { name: "Ordered: Toilet paper" })).toBeInTheDocument();
  expect(await sentBodies(fetchMock, patchOf(paperOrdered))).toEqual([
    { version: 1, status: "TO_BUY" },
  ]);
});

it("sends two quick taps once", async () => {
  const answer = later(Response.json({ ...oilToBuy, status: "DONE" }));
  const fetchMock = renderList({ [patchOf(oilToBuy)]: answer.answer });
  const button = await screen.findByRole("button", { name: "Bought: Olive oil" });
  fireEvent.click(button);
  fireEvent.click(button);
  await waitFor(async () => {
    expect(await sentBodies(fetchMock, patchOf(oilToBuy))).not.toHaveLength(0);
  });
  answer.release();
  await screen.findByText("Bought Olive oil.");
  expect(await sentBodies(fetchMock, patchOf(oilToBuy))).toHaveLength(1);
});

it.each<[string, object[], string]>([
  [
    "ordered",
    [{ ...oilToBuy, status: "ORDERED", orderedBy: "Ben", version: 1 }],
    "Ben has already ordered this.",
  ],
  ["gone", [], "This is no longer on the list."],
  ["changed", [{ ...oilToBuy, version: 2 }], "Someone else changed this first."],
])("says what happened when the entry was %s first", async (_, now, words) => {
  renderList({
    [`GET ${LIST}`]: inTurn(list(oilToBuy), list(...now)),
    [patchOf(oilToBuy)]: problem(409, "version-conflict", "Conflict"),
  });
  await tap("Ordered: Olive oil");
  expect(await screen.findByRole("alert")).toHaveTextContent(words);
});

it("says so when the entry was removed", async () => {
  renderList({
    [`GET ${LIST}`]: inTurn(list(oilToBuy), list()),
    [patchOf(oilToBuy)]: problem(404, "entry-not-found", "Gone"),
  });
  await tap("Ordered: Olive oil");
  expect(await screen.findByRole("alert")).toHaveTextContent("This is no longer on the list.");
});

it("keeps an open field while the list loads again, until its entry is gone", async () => {
  renderList({
    [`GET ${LIST}`]: inTurn(
      list(paperToBuy),
      list({ ...paperToBuy, amount: 0, suggestedQuantity: 2, version: 0 }, candles),
      list(candles),
    ),
  });
  await tap("Ordered: Toilet paper");
  await userEvent.keyboard("12");
  comeBack();
  await screen.findByText("Birthday candles");
  expect(screen.getByRole("textbox", { name: "How many?" })).toHaveValue("12");
  comeBack();
  await waitFor(() => {
    expect(screen.queryByRole("textbox", { name: "How many?" })).not.toBeInTheDocument();
  });
});

// Everything arrived

const oilOrdered = {
  ...oilToBuy,
  status: "ORDERED",
  orderedBy: "Ben",
  orderedAt: "2026-12-29T11:00:00Z",
  version: 1,
};

it("lets everything arrive, one after the other", async () => {
  const first = later(Response.json({ ...soapOrdered, status: "DONE" }));
  const fetchMock = renderList({
    [`GET ${LIST}`]: inTurn(list(paperOrdered, soapOrdered, oilOrdered), list()),
    [patchOf(soapOrdered)]: first.answer,
    [patchOf(paperOrdered)]: Response.json(paperArrived),
    [patchOf(oilOrdered)]: Response.json({ ...oilOrdered, status: "DONE" }),
  });
  const button = await screen.findByRole("button", { name: "Everything arrived" });
  fireEvent.click(button);
  fireEvent.click(button);
  await waitFor(async () => {
    expect(await sentBodies(fetchMock, patchOf(soapOrdered))).toHaveLength(1);
  });
  expect(await sentBodies(fetchMock, patchOf(paperOrdered))).toHaveLength(0);
  first.release();
  expect(await screen.findByText("Everything arrived.")).toBeInTheDocument();
  expect(await sentBodies(fetchMock, patchOf(soapOrdered))).toHaveLength(1);
  expect(await sentBodies(fetchMock, patchOf(paperOrdered))).toEqual([
    { version: 1, status: "DONE", quantity: 8 },
  ]);
  expect(await sentBodies(fetchMock, patchOf(oilOrdered))).toEqual([
    { version: 1, status: "DONE" },
  ]);
});

it("goes on when one is refused, and names what is still on its way", async () => {
  const unknown = { ...paperOrdered, id: "e7", name: "Tea", quantity: undefined };
  const fetchMock = renderList({
    [`GET ${LIST}`]: inTurn(
      list(soapOrdered, unknown, paperOrdered, oilOrdered),
      list(soapOrdered, unknown),
    ),
    [patchOf(soapOrdered)]: problem(400, "invalid-entry", "Too many.", "quantity"),
    [patchOf(paperOrdered)]: Response.json(paperArrived),
    // Somebody else was faster with this one, so it is not on its way any more.
    [patchOf(oilOrdered)]: problem(409, "version-conflict", "Conflict"),
  });
  await tap("Everything arrived");
  expect(await screen.findByRole("alert")).toHaveTextContent("Still on its way: Dish soap, Tea.");
  expect(await sentBodies(fetchMock, patchOf(unknown))).toHaveLength(0);
  expect(await sentBodies(fetchMock, patchOf(paperOrdered))).toHaveLength(1);
});

it("stops when the server cannot be reached", async () => {
  const fetchMock = renderList({
    [`GET ${LIST}`]: inTurn(list(soapOrdered, paperOrdered), list(paperOrdered)),
    [patchOf(soapOrdered)]: offline,
  });
  await tap("Everything arrived");
  expect(await screen.findByRole("alert")).toHaveTextContent("The server could not be reached.");
  expect(await sentBodies(fetchMock, patchOf(paperOrdered))).toHaveLength(0);
  // The answer was lost, not the change.
  await waitFor(() => {
    expect(names("On its way")).toEqual(["Toilet paper"]);
  });
});

it("does not say that everything arrived when somebody had put an order back", async () => {
  renderList({
    [`GET ${LIST}`]: inTurn(
      list(paperOrdered, soapOrdered),
      list({ ...paperToBuy, version: 2 }, soapOrdered),
    ),
    [patchOf(paperOrdered)]: problem(409, "version-conflict", "Conflict"),
    [patchOf(soapOrdered)]: problem(400, "invalid-entry", "Too many.", "quantity"),
  });
  await tap("Everything arrived");
  expect(await screen.findByRole("alert")).toHaveTextContent(
    "Still on its way: Dish soap. Put back by someone, so not counted: Toilet paper.",
  );
  expect(screen.queryByText("Everything arrived.")).not.toBeInTheDocument();
});

it.each([
  ["works", Response.json(candles, { status: 201 })],
  ["is refused", problem(409, "too-many-entries", "Full")],
])("leaves the keyboard where the person went when adding %s late", async (_, response) => {
  const answer = later(response);
  const fetchMock = renderList({
    [`GET ${LIST}`]: list(paperToBuy),
    [`POST ${LIST}`]: answer.answer,
  });
  await screen.findByText("1 left, minimum 2");
  await userEvent.type(field(), "Birthday candles{Enter}");
  await waitFor(async () => {
    expect(await sentBodies(fetchMock, `POST ${LIST}`)).toHaveLength(1);
  });
  await tap("Ordered: Toilet paper");
  await userEvent.keyboard("1");
  answer.release();
  await screen.findByText(/^Added Birthday candles|^People can add 200/);
  await userEvent.keyboard("2");
  expect(screen.getByRole("textbox", { name: "How many?" })).toHaveValue("12");
});
