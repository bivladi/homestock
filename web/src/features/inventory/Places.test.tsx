import { render, screen, waitFor, within } from "@testing-library/react";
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
  offline,
  problem,
  sentBodies,
} from "../../testing/testing";
import { Places } from "./Places";

const path = `/api/households/${apartment.id}/places`;
const attic = { id: "p3", name: "Attic", itemCount: 0, version: 0 };

afterEach(() => {
  vi.unstubAllGlobals();
});

function renderPlaces(answers: Answers = {}, role: Role = "MEMBER") {
  const fetchMock = fakeBff({
    [`GET ${path}`]: Response.json([attic, bathroom, kitchen]),
    ...answers,
  });
  render(
    <Queries>
      <MemoryRouter>
        <Places household={{ ...apartment, role }} />
      </MemoryRouter>
    </Queries>,
  );
  return fetchMock;
}

function row(name: string) {
  return within(screen.getByRole("listitem", { name }));
}

it("shows each place and how many items it has", async () => {
  renderPlaces();
  await screen.findAllByRole("listitem");
  expect(row("Attic").getByText("0 items")).toBeInTheDocument();
  expect(row("Bathroom").getByText("1 item")).toBeInTheDocument();
  expect(row("Kitchen").getByText("2 items")).toBeInTheDocument();
});

it("shows a viewer no controls", async () => {
  renderPlaces({}, "VIEWER");
  await screen.findAllByRole("listitem");
  expect(screen.queryByRole("button")).not.toBeInTheDocument();
  expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
});

it("says so when there are none, or they cannot be loaded", async () => {
  renderPlaces({ [`GET ${path}`]: Response.json([]) });
  expect(await screen.findByText("No places yet.")).toBeInTheDocument();
});

it("says so when the places cannot be loaded", async () => {
  renderPlaces({ [`GET ${path}`]: offline });
  expect(await screen.findByRole("alert")).toHaveTextContent("The server could not be reached.");
});

it("adds a place", async () => {
  const fetchMock = renderPlaces({
    [`GET ${path}`]: inTurn(Response.json([bathroom]), Response.json([attic, bathroom])),
    [`POST ${path}`]: Response.json(attic, { status: 201 }),
  });
  await screen.findAllByRole("listitem");
  await userEvent.type(screen.getByRole("textbox", { name: "New place" }), " Attic ");
  await userEvent.click(screen.getByRole("button", { name: "Add place" }));

  expect(await screen.findByRole("listitem", { name: "Attic" })).toBeInTheDocument();
  expect(screen.getByRole("textbox", { name: "New place" })).toHaveValue("");
  expect(await sentBodies(fetchMock, `POST ${path}`)).toEqual([{ name: "Attic" }]);
});

it.each([
  ["name-taken", "This name is already in use."],
  ["too-many-places", "A household can have 50 places. Remove one first."],
])("says why a place was not added: %s", async (code, words) => {
  renderPlaces({ [`POST ${path}`]: problem(409, code, "No.") });
  await screen.findAllByRole("listitem");
  await userEvent.type(screen.getByRole("textbox", { name: "New place" }), "Attic{Enter}");
  await waitFor(() => {
    expect(screen.getByRole("textbox", { name: "New place" })).toHaveAccessibleDescription(words);
  });
});

it("renames a place", async () => {
  const bath = { ...bathroom, name: "Bath", version: 1 };
  const fetchMock = renderPlaces({
    [`GET ${path}`]: inTurn(Response.json([bathroom]), Response.json([bath])),
    [`PATCH ${path}/${bathroom.id}`]: Response.json(bath),
  });
  await userEvent.click(await screen.findByRole("button", { name: "Rename Bathroom" }));
  const field = screen.getByRole("textbox", { name: "New name of Bathroom" });
  expect(field).toHaveFocus();
  expect(field).toHaveValue("Bathroom");
  await userEvent.clear(field);
  await userEvent.type(field, "Bath{Enter}");

  expect(await screen.findByRole("listitem", { name: "Bath" })).toBeInTheDocument();
  await waitFor(() => {
    expect(screen.getByRole("button", { name: "Rename Bath" })).toHaveFocus();
  });
  expect(await sentBodies(fetchMock, `PATCH ${path}/${bathroom.id}`)).toEqual([
    { version: 0, name: "Bath" },
  ]);
});

it("keeps the new name in the field when it is refused", async () => {
  renderPlaces({
    [`PATCH ${path}/${bathroom.id}`]: problem(409, "name-taken", "This name is already in use."),
  });
  await userEvent.click(await screen.findByRole("button", { name: "Rename Bathroom" }));
  const field = screen.getByRole("textbox", { name: "New name of Bathroom" });
  await userEvent.clear(field);
  await userEvent.type(field, "kitchen{Enter}");
  await waitFor(() => {
    expect(field).toHaveAccessibleDescription("This name is already in use.");
  });
  expect(field).toHaveValue("kitchen");
  expect(field).toHaveFocus();

  await userEvent.click(screen.getByRole("button", { name: "Cancel" }));
  expect(screen.getByRole("button", { name: "Rename Bathroom" })).toHaveFocus();
});

it.each([
  [attic, "Remove Attic?"],
  [bathroom, "Remove Bathroom? 1 item loses this label."],
  [kitchen, "Remove Kitchen? 2 items lose this label."],
])("says what removing means: $name", async (place, question) => {
  renderPlaces();
  await userEvent.click(await screen.findByRole("button", { name: `Remove ${place.name}` }));
  expect(screen.getByRole("group", { name: question })).toBeInTheDocument();
  await userEvent.click(screen.getByRole("button", { name: "Cancel" }));
  expect(screen.getByRole("button", { name: `Remove ${place.name}` })).toHaveFocus();
});

it("removes a place", async () => {
  renderPlaces({
    [`GET ${path}`]: inTurn(Response.json([bathroom, kitchen]), Response.json([kitchen])),
    [`DELETE ${path}/${bathroom.id}`]: new Response(null, { status: 204 }),
  });
  await userEvent.click(await screen.findByRole("button", { name: "Remove Bathroom" }));
  await userEvent.click(screen.getByRole("button", { name: "Remove" }));
  await waitFor(() => {
    expect(screen.queryByRole("listitem", { name: "Bathroom" })).not.toBeInTheDocument();
  });
  await waitFor(() => {
    expect(screen.getByRole("heading", { name: "Places" })).toHaveFocus();
  });
});

it("says so when somebody else removed the place first", async () => {
  renderPlaces({
    [`GET ${path}`]: inTurn(Response.json([bathroom, kitchen]), Response.json([kitchen])),
    [`DELETE ${path}/${bathroom.id}`]: problem(404, "place-not-found", "Gone"),
  });
  await userEvent.click(await screen.findByRole("button", { name: "Remove Bathroom" }));
  await userEvent.click(screen.getByRole("button", { name: "Remove" }));
  expect(await screen.findByRole("alert")).toHaveTextContent("This place no longer exists.");
  await waitFor(() => {
    expect(screen.queryByRole("listitem", { name: "Bathroom" })).not.toBeInTheDocument();
  });
});

it("keeps another rename open when an earlier one is answered", async () => {
  const saving = later(Response.json({ ...bathroom, name: "Bath", version: 1 }));
  renderPlaces({
    [`GET ${path}`]: inTurn(
      Response.json([bathroom, kitchen]),
      Response.json([{ ...bathroom, name: "Bath", version: 1 }, kitchen]),
    ),
    [`PATCH ${path}/${bathroom.id}`]: saving.answer,
  });
  await userEvent.click(await screen.findByRole("button", { name: "Rename Bathroom" }));
  const first = screen.getByRole("textbox", { name: "New name of Bathroom" });
  await userEvent.clear(first);
  await userEvent.type(first, "Bath{Enter}");
  await userEvent.click(screen.getByRole("button", { name: "Rename Kitchen" }));
  await userEvent.type(screen.getByRole("textbox", { name: "New name of Kitchen" }), " cupboard");

  saving.release();

  expect(await screen.findByRole("listitem", { name: "Bath" })).toBeInTheDocument();
  await new Promise((resolve) => setTimeout(resolve, 20));
  expect(screen.getByRole("textbox", { name: "New name of Kitchen" })).toHaveValue(
    "Kitchen cupboard",
  );
});
