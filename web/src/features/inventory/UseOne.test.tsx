import { focusManager } from "@tanstack/react-query";
import { act, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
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
  oatMilk,
  offline,
  paper,
  problem,
  sentBodies,
  sentHeaders,
  soap,
  undonePaper,
  usedPaper,
} from "../../testing/testing";
import { Items } from "./Items";

const path = `/api/households/${apartment.id}`;
const post = `POST ${path}/changes`;
const list = (amount: number, low = false) =>
  Response.json([soap, oatMilk, { ...paper, amount, low }]);
const used = (amountAfter: number) =>
  Response.json({ ...usedPaper, id: `c${String(amountAfter)}`, amountAfter }, { status: 201 });

afterEach(() => {
  focusManager.setFocused(undefined);
  vi.unstubAllGlobals();
});

function renderItems(answers: Answers, role: Role = "MEMBER") {
  const fetchMock = fakeBff({
    [`GET ${path}/items`]: list(8),
    [`GET ${path}/places`]: Response.json([bathroom, kitchen]),
    ...answers,
  });
  render(
    <Queries>
      <MemoryRouter>
        <Items household={{ ...apartment, role }} />
      </MemoryRouter>
    </Queries>,
  );
  return fetchMock;
}

const button = () => screen.findByRole("button", { name: "Use one Toilet paper" });
const row = () => {
  const found = screen.getByRole("link", { name: "Toilet paper" }).closest("li");
  if (found === null) throw new Error("no row");
  return found;
};

function comeBackToTheTab() {
  act(() => {
    focusManager.setFocused(false);
    focusManager.setFocused(true);
  });
}

it.each<[Role, number]>([
  ["VIEWER", 0],
  ["MEMBER", 2],
  ["ADMIN", 2],
  ["OWNER", 2],
])("offers a %s to use what is counted: %i", async (role, buttons) => {
  renderItems({}, role);
  await screen.findByRole("link", { name: "Toilet paper" });
  expect(screen.queryAllByRole("button", { name: /^Use one/ })).toHaveLength(buttons);
  expect(screen.queryByRole("button", { name: "Use one Oat Milk" })).not.toBeInTheDocument();
});

it("uses one, shows the new amount at once and what is low after loading again", async () => {
  const reload = later(list(1, true));
  const fetchMock = renderItems({
    [`GET ${path}/items`]: inTurn(list(2), () => Promise.resolve(reload.answer())),
    [post]: used(1),
  });
  await userEvent.click(await button());

  await waitFor(() => {
    expect(row()).toHaveTextContent("1 rolls");
  });
  expect(row()).not.toHaveTextContent("low");
  expect(screen.getByRole("status")).toHaveTextContent("Used 1 Toilet paper, 1 left.");
  expect(await sentBodies(fetchMock, post)).toEqual([
    { type: "USED", itemId: paper.id, quantity: 1 },
  ]);
  reload.release();
  await waitFor(() => {
    expect(row()).toHaveTextContent("low");
  });
  expect(await button()).toHaveFocus();
});

it("counts every one of several quick taps, one after the other", async () => {
  const first = later(used(7));
  const fetchMock = renderItems({
    [`GET ${path}/items`]: inTurn(list(8), list(5)),
    [post]: inTurn(() => Promise.resolve(first.answer()), used(6), used(5)),
  });
  const minus = await button();
  await userEvent.click(minus);
  await userEvent.click(minus);
  await userEvent.click(minus);
  expect(sentHeaders(fetchMock, post, "Idempotency-Key")).toHaveLength(1);

  first.release();
  await waitFor(() => {
    expect(row()).toHaveTextContent("5 rolls");
  });
  expect(new Set(sentHeaders(fetchMock, post, "Idempotency-Key")).size).toBe(3);
});

it("does not bring the old amount back with a list from before the tap", async () => {
  const old = later(list(8));
  const fresh = later(list(7));
  renderItems({
    [`GET ${path}/items`]: inTurn(
      list(8),
      () => Promise.resolve(old.answer()),
      () => Promise.resolve(fresh.answer()),
    ),
    [post]: used(7),
  });
  const minus = await button();
  comeBackToTheTab();
  await userEvent.click(minus);
  await waitFor(() => {
    expect(row()).toHaveTextContent("7 rolls");
  });
  old.release();
  await new Promise((resolve) => setTimeout(resolve, 20));
  expect(row()).toHaveTextContent("7 rolls");
  fresh.release();
});

it("repeats a lost tap with its key while the amount looks the same", async () => {
  const fetchMock = renderItems({ [post]: inTurn(offline, used(7), used(6)) });
  const minus = await button();
  await userEvent.click(minus);
  expect(await screen.findByRole("alert")).toHaveTextContent(
    "The server could not be reached. Check your connection and try again.",
  );
  await userEvent.click(minus);
  await waitFor(() => {
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });
  await userEvent.click(minus);
  await waitFor(() => {
    expect(sentHeaders(fetchMock, post, "Idempotency-Key")).toHaveLength(3);
  });
  const [lost, repeated, next] = sentHeaders(fetchMock, post, "Idempotency-Key");
  expect(repeated).toBe(lost);
  expect(next).not.toBe(lost);
});

it("counts a new tap once the list shows that the lost one arrived", async () => {
  const fetchMock = renderItems({
    [`GET ${path}/items`]: inTurn(list(8), list(7)),
    [post]: inTurn(offline, used(6)),
  });
  await userEvent.click(await button());
  await waitFor(() => {
    expect(row()).toHaveTextContent("7 rolls");
  });
  await userEvent.click(await button());
  await waitFor(() => {
    expect(sentHeaders(fetchMock, post, "Idempotency-Key")).toHaveLength(2);
  });
  const [lost, next] = sentHeaders(fetchMock, post, "Idempotency-Key");
  expect(next).not.toBe(lost);
});

it("takes the last tap back", async () => {
  const fetchMock = renderItems({
    [`GET ${path}/items`]: inTurn(list(8), list(7), list(8)),
    [post]: inTurn(used(7), Response.json(undonePaper, { status: 201 })),
  });
  await userEvent.click(await button());
  await userEvent.click(await screen.findByRole("button", { name: "Undo" }));

  await waitFor(() => {
    expect(screen.getByRole("status")).toHaveTextContent("Undone.");
  });
  expect(row()).toHaveTextContent("8 rolls");
  expect(screen.queryByRole("button", { name: "Undo" })).not.toBeInTheDocument();
  expect(await sentBodies(fetchMock, post)).toEqual([
    { type: "USED", itemId: paper.id, quantity: 1 },
    { type: "UNDO", changeId: "c7" },
  ]);
  // The button is gone, so the keyboard would start again at the top of the page.
  expect(document.activeElement).not.toBe(document.body);
});

it("says so when somebody was faster with undoing", async () => {
  renderItems({ [post]: inTurn(used(7), problem(409, "already-undone", "Undone")) });
  await userEvent.click(await button());
  await userEvent.click(await screen.findByRole("button", { name: "Undo" }));
  expect(await screen.findByRole("alert")).toHaveTextContent("Someone has already undone this.");
  expect(screen.queryByRole("button", { name: "Undo" })).not.toBeInTheDocument();
});

it("keeps offering to undo when the server could not be reached", async () => {
  const fetchMock = renderItems({ [post]: inTurn(used(7), offline) });
  await userEvent.click(await button());
  await userEvent.click(await screen.findByRole("button", { name: "Undo" }));
  await screen.findByRole("alert");
  await userEvent.click(screen.getByRole("button", { name: "Undo" }));
  await waitFor(() => {
    expect(sentHeaders(fetchMock, post, "Idempotency-Key")).toHaveLength(3);
  });
  const [, first, second] = sentHeaders(fetchMock, post, "Idempotency-Key");
  expect(second).toBe(first);
});

it.each([
  [409, "none-left", "Nothing is left to use."],
  [409, "not-counted", "This item is not counted any more."],
  [404, "item-not-found", "This item no longer exists."],
])("explains %i %s, loads the list again and drops the taps behind", async (status, code, text) => {
  const refusal = later(problem(status, code, "Refused"));
  const fetchMock = renderItems({
    [`GET ${path}/items`]: inTurn(list(1), Response.json([soap])),
    [post]: () => refusal.answer(),
  });
  const minus = await button();
  await userEvent.click(minus);
  await userEvent.click(minus);
  refusal.release();
  expect(await screen.findByRole("alert")).toHaveTextContent(text);
  await waitFor(() => {
    expect(screen.queryByRole("link", { name: "Toilet paper" })).not.toBeInTheDocument();
  });
  expect(sentHeaders(fetchMock, post, "Idempotency-Key")).toHaveLength(1);
  expect(within(screen.getByRole("status")).queryByText(/Used/)).not.toBeInTheDocument();
});

it("counts a lost second tap once when it is repeated", async () => {
  const slow = later(used(7));
  const fetchMock = renderItems({
    [`GET ${path}/items`]: inTurn(list(8), offline),
    [post]: inTurn(() => slow.answer(), offline, used(6)),
  });
  const minus = await button();
  await userEvent.click(minus);
  await userEvent.click(minus);
  slow.release();
  await screen.findByText(/Check your connection and try again/);
  expect(row()).toHaveTextContent("7 rolls");
  await userEvent.click(minus);
  await waitFor(() => {
    expect(sentHeaders(fetchMock, post, "Idempotency-Key")).toHaveLength(3);
  });
  const [first, lost, repeated] = sentHeaders(fetchMock, post, "Idempotency-Key");
  expect(lost).not.toBe(first);
  expect(repeated).toBe(lost);
});

it("counts a new tap when the amount is back where it was", async () => {
  const fetchMock = renderItems({
    // The lost tap arrived. Then somebody took it back.
    [`GET ${path}/items`]: inTurn(list(8), list(7), list(8)),
    [post]: inTurn(offline, used(7)),
  });
  await userEvent.click(await button());
  await waitFor(() => {
    expect(row()).toHaveTextContent("7 rolls");
  });
  comeBackToTheTab();
  await waitFor(() => {
    expect(row()).toHaveTextContent("8 rolls");
  });
  await userEvent.click(await button());
  await waitFor(() => {
    expect(sentHeaders(fetchMock, post, "Idempotency-Key")).toHaveLength(2);
  });
  const [lost, next] = sentHeaders(fetchMock, post, "Idempotency-Key");
  expect(next).not.toBe(lost);
});

it("counts a tap on another item behind one that is refused, and says which was refused", async () => {
  const refusal = later(problem(409, "none-left", "Refused"));
  const fetchMock = renderItems({ [post]: inTurn(() => refusal.answer(), used(7)) });
  await userEvent.click(await screen.findByRole("button", { name: "Use one Dish soap" }));
  await userEvent.click(await button());
  refusal.release();
  await waitFor(() => {
    expect(screen.getByRole("status")).toHaveTextContent("Used 1 Toilet paper, 7 left.");
  });
  expect(screen.getByRole("alert")).toHaveTextContent("Dish soap: Nothing is left to use.");
  expect(await sentBodies(fetchMock, post)).toHaveLength(2);

  // The next tap starts afresh.
  await userEvent.click(await button());
  await waitFor(() => {
    expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  });
});

it("undoes once for two quick taps", async () => {
  const undoing = later(Response.json(undonePaper, { status: 201 }));
  const fetchMock = renderItems({
    [post]: inTurn(used(7), () => undoing.answer(), problem(409, "already-undone", "Undone")),
  });
  await userEvent.click(await button());
  await userEvent.dblClick(await screen.findByRole("button", { name: "Undo" }));
  undoing.release();
  await waitFor(() => {
    expect(screen.getByRole("status")).toHaveTextContent("Undone.");
  });
  expect(screen.queryByRole("alert")).not.toBeInTheDocument();
  expect(await sentBodies(fetchMock, post)).toHaveLength(2);
});
