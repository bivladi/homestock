import { focusManager } from "@tanstack/react-query";
import { act, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes, useNavigate } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import { Queries } from "../../testing/Queries";
import {
  anna,
  apartment,
  type Answers,
  fakeBff,
  inTurn,
  later,
  membersWith,
  offline,
  problem,
} from "../../testing/testing";
import { Home } from "./Home";
import { HouseholdPage } from "./HouseholdPage";

const path = `/api/households/${apartment.id}`;
const DELETE = `DELETE ${path}`;
const gone = "This household does not exist, or you are not a member of it.";

afterEach(() => {
  focusManager.setFocused(undefined);
  vi.unstubAllGlobals();
});

function Back() {
  const navigate = useNavigate();
  return <button onClick={() => void navigate(-1)}>Back</button>;
}

function renderSettings(answers: Answers = {}, household: object = apartment) {
  const fetchMock = fakeBff({
    [`GET ${path}`]: Response.json(household),
    [`GET ${path}/members`]: Response.json(
      membersWith("OWNER", { name: "Ben", role: "MEMBER" }, { name: "Cleo", role: "VIEWER" }),
    ),
    [`GET ${path}/invitations`]: Response.json([]),
    [`GET ${path}/shopping-list/entries`]: Response.json([]),
    "GET /api/households": Response.json([{ id: "h2", name: "Office", role: "VIEWER", toBuy: 0 }]),
    [DELETE]: new Response(null, { status: 204 }),
    ...answers,
  });
  render(
    <Queries>
      <MemoryRouter initialEntries={["/", `/households/${apartment.id}/settings`]} initialIndex={1}>
        <Back />
        <Routes>
          <Route path="/" element={<Home />} />
          <Route path="/households/:id/*" element={<HouseholdPage me={anna} />} />
        </Routes>
      </MemoryRouter>
    </Queries>,
  );
  return fetchMock;
}

function sent(fetchMock: ReturnType<typeof fakeBff>): number {
  return fetchMock.mock.calls.filter(
    ([input]) => input instanceof Request && input.method === "DELETE",
  ).length;
}

async function ask() {
  await userEvent.click(await screen.findByRole("button", { name: "Delete…" }));
  return screen.getByRole("textbox", { name: /^Type the name/ });
}

async function deleteIt(name: string) {
  await userEvent.type(await ask(), name);
  await userEvent.click(screen.getByRole("button", { name: "Delete for good" }));
}

it.each(["ADMIN", "MEMBER", "VIEWER"])("is hidden from the role %s", async (role) => {
  renderSettings({}, { ...apartment, role });
  expect(await screen.findByRole("heading", { name: "Members" })).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: "Delete…" })).not.toBeInTheDocument();
});

it("says what is lost, and sends nothing on Cancel", async () => {
  const fetchMock = renderSettings();

  const field = await ask();

  expect(field).toHaveFocus();
  expect(
    await screen.findByText(
      "This deletes “Apartment” for all 3 members, with its items, list and activity. It cannot be undone.",
    ),
  ).toBeInTheDocument();
  await userEvent.click(screen.getByRole("button", { name: "Cancel" }));
  expect(screen.queryByRole("textbox", { name: /^Type the name/ })).not.toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Delete…" })).toHaveFocus();
  expect(sent(fetchMock)).toBe(0);
});

it("does not speak of others when there are none", async () => {
  renderSettings({ [`GET ${path}/members`]: Response.json(membersWith("OWNER")) });
  await ask();
  expect(
    await screen.findByText(/^This deletes “Apartment” with its items, list and activity\./),
  ).toBeInTheDocument();
});

it.each(["{Enter}", "apartment", "Apartmen", "Office"])("refuses the name %s", async (typed) => {
  const fetchMock = renderSettings();

  await deleteIt(typed);

  const field = screen.getByRole("textbox", { name: /^Type the name/ });
  expect(field).toHaveAccessibleDescription("This is not the name of the household.");
  expect(field).toHaveFocus();
  expect(sent(fetchMock)).toBe(0);
});

it.each([
  ["Apartment", " Apartment "],
  ["Our  flat 👨‍👩‍👧", "Our flat 👨‍👩‍👧"],
  // The same letter, as one character and as two.
  ["Zo\u00eb's flat", "Zoe\u0308's flat"],
  // What the keyboard of a phone makes of what a laptop typed, and the other way round.
  ["Anna's flat", "Anna\u2019s flat"],
  ["Anna\u2019s flat", "Anna's flat"],
  ['The "Nest"', "The \u201cNest\u201d"],
  ["Home - garage", "Home \u2013 garage"],
  ["Wait...", "Wait\u2026"],
  // With and without the invisible character that asks for a coloured heart, and a hidden one.
  ["Home \u2764\ufe0f", "Home \u2764"],
  ["Ho\u200bme", "Home"],
])("deletes %j when someone types %j", async (name, typed) => {
  const fetchMock = renderSettings({}, { ...apartment, name });

  await deleteIt(typed);

  expect(await screen.findByRole("status")).toHaveTextContent("was deleted.");
  expect(sent(fetchMock)).toBe(1);
});

it("sends one request on a double click, and ends at home", async () => {
  const answer = later(new Response(null, { status: 204 }));
  const fetchMock = renderSettings({ [DELETE]: answer.answer });

  await userEvent.type(await ask(), "Apartment");
  await userEvent.dblClick(screen.getByRole("button", { name: "Delete for good" }));
  answer.release();

  expect(await screen.findByText("Apartment was deleted.")).toHaveFocus();
  expect(await screen.findByRole("link", { name: "Office" })).toBeInTheDocument();
  expect(screen.queryByRole("link", { name: "Apartment" })).not.toBeInTheDocument();
  expect(sent(fetchMock)).toBe(1);

  await userEvent.click(screen.getByRole("button", { name: "Back" }));
  expect(await screen.findByRole("link", { name: "Office" })).toBeInTheDocument();
  expect(screen.queryByRole("heading", { name: "Apartment" })).not.toBeInTheDocument();
});

it("says so also when it was the last household", async () => {
  renderSettings({ "GET /api/households": Response.json([]) });
  await deleteIt("Apartment");
  expect(await screen.findByText("Apartment was deleted.")).toBeInTheDocument();
  expect(
    await screen.findByRole("heading", { name: "Create your first household" }),
  ).toBeInTheDocument();
});

it.each([
  ["was lost", offline],
  ["was an error of a server on the way", new Response(null, { status: 502 })],
])("counts as deleted when the answer to the first try %s", async (_, first) => {
  renderSettings({ [DELETE]: inTurn(first, problem(404, "household-not-found", "No.")) });
  await deleteIt("Apartment");
  await screen.findByRole("alert");

  await userEvent.click(screen.getByRole("button", { name: "Delete for good" }));

  expect(await screen.findByText("Apartment was deleted.")).toBeInTheDocument();
});

/** Another owner removed Anna, and the household is still there. */
it("does not say deleted when the first try finds nothing", async () => {
  renderSettings({ [DELETE]: problem(404, "household-not-found", "No.") });

  await deleteIt("Apartment");

  expect(await screen.findByRole("alert")).toHaveTextContent(gone);
  expect(screen.queryByText("Apartment was deleted.")).not.toBeInTheDocument();
});

it.each([
  ["cannot be reached", offline, "The server could not be reached."],
  ["refuses", problem(403, "not-allowed", "No."), "Your role does not allow this."],
])("keeps what was typed when the server %s", async (_, answer, message) => {
  renderSettings({ [DELETE]: answer });

  await deleteIt("Apartment");

  expect(await screen.findByRole("alert")).toHaveTextContent(message);
  expect(screen.getByRole("textbox", { name: /^Type the name/ })).toHaveValue("Apartment");
  expect(screen.getByRole("button", { name: "Delete for good" })).toBeEnabled();
});

it("leaves someone who opened another page there, and forgets the household", async () => {
  const answer = later(new Response(null, { status: 204 }));
  let deleted = false;
  renderSettings({
    [DELETE]: answer.answer,
    [`GET ${path}/items`]: () =>
      deleted ? problem(404, "household-not-found", "No.") : Response.json([]),
    [`GET ${path}/places`]: () => Response.json([]),
  });
  await deleteIt("Apartment");
  await userEvent.click(screen.getByRole("link", { name: "Items" }));
  expect(await screen.findByText(/no items/i)).toBeInTheDocument();

  deleted = true;
  answer.release();

  expect(await screen.findByText(gone)).toBeInTheDocument();
  expect(screen.queryByText("Apartment was deleted.")).not.toBeInTheDocument();
});

/** Ben has a page of the household open while Anna deletes it. */
it.each(["to-buy", "items", "activity", "settings"])(
  "tells another member on the tab %s that it is gone",
  async (tab) => {
    let deleted = false;
    const missing = problem(404, "household-not-found", "No.");
    const either = (body: unknown) => () => (deleted ? missing.clone() : Response.json(body));
    fakeBff({
      [`GET ${path}`]: either(apartment),
      [`GET ${path}/members`]: either(membersWith("OWNER")),
      [`GET ${path}/invitations`]: either([]),
      [`GET ${path}/items`]: either([]),
      [`GET ${path}/places`]: either([]),
      [`GET ${path}/changes`]: either({ changes: [], more: false }),
      [`GET ${path}/shopping-list/entries`]: either([]),
      [`PATCH ${path}`]: missing,
    });
    render(
      <Queries>
        <MemoryRouter initialEntries={[`/households/${apartment.id}/${tab}`]}>
          <Routes>
            <Route path="/households/:id/*" element={<HouseholdPage me={anna} />} />
          </Routes>
        </MemoryRouter>
      </Queries>,
    );
    await screen.findByRole("heading", { name: "Apartment" });
    await act(() => new Promise((resolve) => setTimeout(resolve, 20)));

    deleted = true;
    if (tab === "settings") {
      await userEvent.click(screen.getByRole("button", { name: "Save" }));
    } else {
      act(() => {
        focusManager.setFocused(false);
        focusManager.setFocused(true);
      });
    }

    expect(await screen.findByText(gone)).toBeInTheDocument();
  },
);
