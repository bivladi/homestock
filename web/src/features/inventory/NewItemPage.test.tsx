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
  problem,
  sentBodies,
  sentHeaders,
} from "../../testing/testing";
import { Items } from "./Items";
import { NewItemPage } from "./NewItemPage";

const path = `/api/households/${apartment.id}`;
const post = `POST ${path}/items`;

afterEach(() => {
  vi.unstubAllGlobals();
});

function apartmentOf(role: Role) {
  return { ...apartment, role };
}

function renderPage(answers: Answers, role: Role = "MEMBER") {
  const fetchMock = fakeBff({
    [`GET ${path}/places`]: Response.json([bathroom, kitchen]),
    ...answers,
  });
  render(
    <Queries>
      <MemoryRouter initialEntries={["/new"]}>
        <Routes>
          <Route path="/new" element={<NewItemPage household={apartmentOf(role)} />} />
          <Route path={`/households/${apartment.id}/items`} element={<p>The list</p>} />
        </Routes>
      </MemoryRouter>
    </Queries>,
  );
  return fetchMock;
}

function field(name: string) {
  return screen.getByRole("textbox", { name });
}

async function save() {
  await userEvent.click(screen.getByRole("button", { name: "Add item" }));
}

const created = () => Response.json(paper, { status: 201 });

it("adds what the person filled in, and goes back to the list", async () => {
  const fetchMock = renderPage({ [post]: created() });
  expect(field("Minimum")).toHaveValue("2");

  await userEvent.type(field("Name"), " Toilet paper ");
  await userEvent.type(field("Amount"), "8");
  await userEvent.type(field("Unit, such as rolls"), "rolls");
  await userEvent.click(await screen.findByRole("checkbox", { name: "Bathroom" }));
  await save();

  expect(await screen.findByText("The list")).toBeInTheDocument();
  expect(await sentBodies(fetchMock, post)).toEqual([
    { name: "Toilet paper", amount: 8, unit: "rolls", minimum: 2, placeIds: [bathroom.id] },
  ]);
});

it("adds an item that is not counted", async () => {
  const fetchMock = renderPage({ [post]: created() });

  await userEvent.type(field("Name"), "Olive oil");
  await userEvent.click(screen.getByRole("checkbox", { name: "Count this item" }));
  expect(screen.queryByRole("textbox", { name: "Amount" })).not.toBeInTheDocument();
  await save();

  expect(await screen.findByText("The list")).toBeInTheDocument();
  expect(await sentBodies(fetchMock, post)).toEqual([
    { name: "Olive oil", minimum: 2, placeIds: [] },
  ]);
});

it("says what is missing before it sends anything", async () => {
  const fetchMock = renderPage({ [post]: created() });
  await userEvent.type(field("Amount"), "2,5");
  await userEvent.clear(field("Minimum"));
  await save();

  expect(field("Name")).toHaveAccessibleDescription("Enter a name.");
  expect(field("Amount")).toHaveAccessibleDescription("Enter a whole number from 0 to 9999.");
  expect(field("Minimum")).toHaveAccessibleDescription("Enter a whole number from 0 to 9999.");
  expect(await sentBodies(fetchMock, post)).toEqual([]);
});

it.each([
  ["Name", problem(409, "name-taken", "This name is already in use.", "name")],
  ["Unit, such as rolls", problem(400, "invalid-item", "Too long.", "unit")],
])("shows a problem of the server next to the field %s", async (name, answer) => {
  renderPage({ [post]: answer });
  await userEvent.type(field("Name"), "Milk");
  await userEvent.type(field("Amount"), "1");
  await save();
  await waitFor(() => {
    expect(field(name)).toHaveAccessibleDescription(/\w+/);
  });
  expect(field("Name")).toHaveValue("Milk");
});

it("repeats a lost request with the same key, and sends an edited form with a new one", async () => {
  const fetchMock = renderPage({
    [post]: inTurn(
      offline,
      offline,
      problem(409, "name-taken", "This name is already in use.", "name"),
    ),
  });
  await userEvent.type(field("Name"), "Milk");
  await userEvent.type(field("Amount"), "1");
  await save();
  expect(await screen.findByRole("alert")).toHaveTextContent(
    "The server could not be reached. Check your connection and try again.",
  );
  await save();
  await waitFor(() => {
    expect(sentHeaders(fetchMock, post, "Idempotency-Key")).toHaveLength(2);
  });
  await waitFor(() => {
    expect(screen.getByRole("button", { name: "Add item" })).toBeEnabled();
  });
  await userEvent.type(field("Amount"), "0");
  await save();

  // The first request may have arrived, so the person learns where to look.
  await waitFor(() => {
    expect(field("Name")).toHaveAccessibleDescription(
      "This name is already in use. Your first try may have been saved: check the list.",
    );
  });
  const [first, second, third] = sentHeaders(fetchMock, post, "Idempotency-Key");
  expect(first).toMatch(/^[0-9a-f-]{36}$/);
  expect(second).toBe(first);
  expect(third).not.toBe(first);
});

it("adds a new place and selects it", async () => {
  const attic = { id: "p3", name: "Attic", itemCount: 0, version: 0 };
  const fetchMock = renderPage({
    [`GET ${path}/places`]: inTurn(Response.json([bathroom]), Response.json([attic, bathroom])),
    [`POST ${path}/places`]: Response.json(attic, { status: 201 }),
    [post]: created(),
  });
  await screen.findByRole("checkbox", { name: "Bathroom" });
  // Enter adds the place. It does not send the whole form.
  await userEvent.type(field("New place"), "Attic{Enter}");

  expect(await screen.findByRole("checkbox", { name: "Attic" })).toBeChecked();
  expect(field("New place")).toHaveValue("");
  expect(screen.getByRole("checkbox", { name: "Bathroom" })).not.toBeChecked();
  expect(await sentBodies(fetchMock, post)).toEqual([]);

  await userEvent.type(field("Name"), "Lamp");
  await userEvent.type(field("Amount"), "1");
  await save();
  expect(await screen.findByText("The list")).toBeInTheDocument();
  expect(await sentBodies(fetchMock, post)).toEqual([
    { name: "Lamp", amount: 1, minimum: 2, placeIds: [attic.id] },
  ]);
});

it("does not lose a new place that was typed but not added", async () => {
  const attic = { id: "p3", name: "Attic", itemCount: 0, version: 0 };
  const fetchMock = renderPage({
    [`POST ${path}/places`]: Response.json(attic, { status: 201 }),
    [post]: created(),
  });
  await screen.findByRole("checkbox", { name: "Bathroom" });
  await userEvent.type(field("Name"), "Lamp");
  await userEvent.type(field("Amount"), "1");
  await userEvent.type(field("New place"), "Attic");
  await save();

  expect(await screen.findByText("The list")).toBeInTheDocument();
  expect(await sentBodies(fetchMock, post)).toMatchObject([{ placeIds: [attic.id] }]);
});

it("shows why a new place was refused, next to its field", async () => {
  renderPage({
    [`POST ${path}/places`]: problem(409, "name-taken", "This name is already in use.", "name"),
  });
  await userEvent.type(field("New place"), "bathroom{Enter}");
  await waitFor(() => {
    expect(field("New place")).toHaveAccessibleDescription("This name is already in use.");
  });
});

it("keeps what was typed when a place is gone, and shows the places again", async () => {
  renderPage({
    [`GET ${path}/places`]: inTurn(Response.json([bathroom, kitchen]), Response.json([kitchen])),
    [post]: problem(400, "invalid-item", "One of the places does not exist.", "placeIds"),
  });
  await userEvent.type(field("Name"), "Milk");
  await userEvent.type(field("Amount"), "1");
  await userEvent.click(await screen.findByRole("checkbox", { name: "Bathroom" }));
  await userEvent.click(screen.getByRole("checkbox", { name: "Kitchen" }));
  await save();

  expect(await screen.findByText("One of the places no longer exists.")).toBeInTheDocument();
  await waitFor(() => {
    expect(screen.queryByRole("checkbox", { name: "Bathroom" })).not.toBeInTheDocument();
  });
  expect(field("Name")).toHaveValue("Milk");
  expect(screen.getByRole("checkbox", { name: "Kitchen" })).toBeChecked();
});

it("shows a viewer no form", () => {
  renderPage({}, "VIEWER");
  expect(screen.getByText("Your role does not allow this.")).toBeInTheDocument();
  expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
});

it("shows the new item in the list when the person went there before the answer came", async () => {
  const adding = later(created());
  fakeBff({
    [`GET ${path}/places`]: Response.json([]),
    [`GET ${path}/items`]: inTurn(Response.json([]), Response.json([paper])),
    [post]: adding.answer,
  });
  render(
    <Queries>
      <MemoryRouter initialEntries={["/new"]}>
        <Routes>
          <Route path="/new" element={<NewItemPage household={apartmentOf("MEMBER")} />} />
          <Route
            path={`/households/${apartment.id}/items`}
            element={<Items household={apartmentOf("MEMBER")} />}
          />
        </Routes>
      </MemoryRouter>
    </Queries>,
  );
  await userEvent.type(field("Name"), "Toilet paper");
  await userEvent.type(field("Amount"), "8");
  await save();
  await userEvent.click(screen.getByRole("link", { name: "Items" }));
  expect(await screen.findByText("No items yet.")).toBeInTheDocument();

  adding.release();

  expect(await screen.findByRole("link", { name: "Toilet paper" })).toBeInTheDocument();
});

it("waits for a place that is still being added, then saves the item with it", async () => {
  const attic = { id: "p3", name: "Attic", itemCount: 0, version: 0 };
  const adding = later(Response.json(attic, { status: 201 }));
  const fetchMock = renderPage({ [`POST ${path}/places`]: adding.answer, [post]: created() });
  await screen.findByRole("checkbox", { name: "Bathroom" });
  await userEvent.type(field("Name"), "Lamp");
  await userEvent.type(field("Amount"), "1");
  await userEvent.type(field("New place"), "Attic{Enter}");
  await save();
  adding.release();

  expect(await screen.findByText("The list")).toBeInTheDocument();
  expect(await sentBodies(fetchMock, `POST ${path}/places`)).toHaveLength(1);
  expect(await sentBodies(fetchMock, post)).toMatchObject([{ placeIds: [attic.id] }]);
});
