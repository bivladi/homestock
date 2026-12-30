import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import type { Role } from "../../shared/permissions";
import { Queries } from "../../testing/Queries";
import {
  apartment,
  fakeBff,
  inTurn,
  later,
  offline,
  paper,
  problem,
  sentBodies,
  undonePaper,
  usedPaper,
} from "../../testing/testing";
import { Activity } from "./Activity";

const changes = `/api/households/${apartment.id}/changes`;
const page = (list: object[], more = false) => Response.json({ changes: list, more });

afterEach(() => {
  vi.unstubAllGlobals();
});

function renderActivity(role: Role = "MEMBER") {
  render(
    <Queries>
      <MemoryRouter>
        <Activity household={{ ...apartment, role }} />
      </MemoryRouter>
    </Queries>,
  );
}

it("shows what happened, when, and leads to the item", async () => {
  const removed = {
    ...usedPaper,
    id: "c9",
    type: "REMOVED",
    itemName: "Tea",
    itemRemoved: true,
    undoable: false,
  };
  fakeBff({ [`GET ${changes}`]: page([removed, usedPaper]) });
  renderActivity();

  const [first, second] = await screen.findAllByRole("listitem");
  expect(first).toHaveTextContent("Anna Adams removed Tea");
  expect(second).toHaveTextContent("Anna Adams used 1 Toilet paper, 7 left");
  // In the time zone of the browser.
  const time = new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" });
  expect(second).toHaveTextContent(time.format(new Date(usedPaper.at)));
  const links = screen.getAllByRole("link");
  expect(links).toHaveLength(1);
  expect(links[0]).toHaveAttribute("href", `/households/${apartment.id}/items/${paper.id}`);
});

it.each<[Role, number]>([
  ["VIEWER", 0],
  ["MEMBER", 1],
  ["ADMIN", 1],
  ["OWNER", 1],
])("offers a %s to undo what can be undone: %i", async (role, buttons) => {
  fakeBff({
    [`GET ${changes}`]: page([
      undonePaper,
      { ...usedPaper, undone: true, undoable: false },
      { ...usedPaper, id: "c3" },
    ]),
  });
  renderActivity(role);
  const rows = await screen.findAllByRole("listitem");
  expect(rows[1]).toHaveTextContent("undone");
  expect(rows[2]).not.toHaveTextContent("undone");
  expect(screen.queryAllByRole("button", { name: /^Undo/ })).toHaveLength(buttons);
});

it("undoes a change and shows what became of it", async () => {
  const fetchMock = fakeBff({
    [`GET ${changes}`]: inTurn(
      page([usedPaper]),
      page([undonePaper, { ...usedPaper, undone: true, undoable: false }]),
    ),
    [`POST ${changes}`]: Response.json(undonePaper, { status: 201 }),
  });
  renderActivity();
  await userEvent.click(
    await screen.findByRole("button", { name: "Undo: Anna Adams used 1 Toilet paper, 7 left" }),
  );
  await waitFor(() => {
    expect(screen.getAllByRole("listitem")).toHaveLength(2);
  });
  expect(screen.getByRole("status")).toHaveTextContent("Undone.");
  expect(screen.queryByRole("button")).not.toBeInTheDocument();
  // Its button is gone, so the keyboard stays on the change itself.
  expect(screen.getAllByRole("listitem")[1]).toHaveFocus();
  expect(await sentBodies(fetchMock, `POST ${changes}`)).toEqual([
    { type: "UNDO", changeId: usedPaper.id },
  ]);
});

it("explains why a change cannot be undone", async () => {
  fakeBff({
    [`GET ${changes}`]: page([usedPaper]),
    [`POST ${changes}`]: problem(409, "cannot-undo", "No"),
  });
  renderActivity();
  await userEvent.click(await screen.findByRole("button", { name: /^Undo/ }));
  expect(await screen.findByRole("alert")).toHaveTextContent("This can no longer be undone.");
});

it("shows older changes when asked", async () => {
  const older = { ...usedPaper, id: "c0", amountAfter: 8 };
  const fetchMock = fakeBff({
    [`GET ${changes}`]: inTurn(page([usedPaper], true), page([older])),
  });
  renderActivity();
  await userEvent.click(await screen.findByRole("button", { name: "Show older" }));
  await waitFor(() => {
    expect(screen.getAllByRole("listitem")).toHaveLength(2);
  });
  expect(within(screen.getByRole("list")).getByText(/8 left/)).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Show older" })).not.toBeInTheDocument();
  const asked = fetchMock.mock.calls.map(([input]) =>
    input instanceof Request ? new URL(input.url).search : "",
  );
  expect(asked).toEqual(["", `?before=${usedPaper.id}`]);
});

it("keeps what it shows when older changes cannot be loaded", async () => {
  fakeBff({ [`GET ${changes}`]: inTurn(page([usedPaper], true), offline) });
  renderActivity();
  await userEvent.click(await screen.findByRole("button", { name: "Show older" }));
  expect(await screen.findByRole("alert")).toHaveTextContent("The server could not be reached.");
  expect(screen.getAllByRole("listitem")).toHaveLength(1);
  expect(screen.getByRole("button", { name: "Show older" })).toBeInTheDocument();
});

it("says when nothing has happened, is loading or has failed", async () => {
  const loading = later(page([]));
  const fetchMock = fakeBff({ [`GET ${changes}`]: loading.answer });
  renderActivity();
  expect(screen.getByText("Loading…")).toBeInTheDocument();
  await waitFor(() => {
    expect(fetchMock).toHaveBeenCalled();
  });
  loading.release();
  expect(await screen.findByText("Nothing has happened yet.")).toBeInTheDocument();
  expect(screen.queryByText("Loading…")).not.toBeInTheDocument();
});

it("says when the activity cannot be loaded", async () => {
  fakeBff({ [`GET ${changes}`]: offline });
  renderActivity();
  expect(await screen.findByRole("alert")).toHaveTextContent("The server could not be reached.");
  expect(screen.queryByText("Nothing has happened yet.")).not.toBeInTheDocument();
});
