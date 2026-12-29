import { focusManager } from "@tanstack/react-query";
import { act, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import type { Role } from "../../shared/permissions";
import { Queries } from "../../testing/Queries";
import {
  apartment,
  bathroom,
  fakeBff,
  inTurn,
  kitchen,
  oatMilk,
  offline,
  paper,
  soap,
} from "../../testing/testing";
import { Items } from "./Items";

const path = `/api/households/${apartment.id}`;
const everything = {
  [`GET ${path}/items`]: Response.json([soap, oatMilk, paper]),
  [`GET ${path}/places`]: Response.json([bathroom, kitchen]),
};

afterEach(() => {
  focusManager.setFocused(undefined);
  vi.unstubAllGlobals();
});

function renderItems(role: Role = "MEMBER") {
  render(
    <Queries>
      <MemoryRouter>
        <Items household={{ ...apartment, role }} />
      </MemoryRouter>
    </Queries>,
  );
}

async function names() {
  await screen.findAllByRole("listitem");
  return screen.getAllByRole("listitem").map((row) => row.querySelector("a")?.textContent);
}

it("shows what there is, where, and what is low", async () => {
  fakeBff(everything);
  renderItems();

  expect(await names()).toEqual(["Dish soap", "Oat Milk", "Toilet paper"]);
  const [first, second, third] = screen.getAllByRole("listitem");
  await screen.findByText("Bathroom", { selector: "span" });
  expect(first).toHaveTextContent("1");
  expect(first).toHaveTextContent("low");
  expect(second).toHaveTextContent("not counted");
  expect(second).toHaveTextContent("Kitchen");
  expect(second).not.toHaveTextContent("low");
  expect(third).toHaveTextContent("8 rolls");
  expect(third).toHaveTextContent("Bathroom");
  expect(screen.getByRole("link", { name: "Toilet paper" })).toHaveAttribute(
    "href",
    `/households/${apartment.id}/items/${paper.id}`,
  );
});

it("sorts names as people do, not by their codes", async () => {
  const named = (id: string, name: string) => ({ ...paper, id, name, placeIds: ["a", "o", "z"] });
  fakeBff({
    [`GET ${path}/items`]: Response.json([
      named("1", "Milk"),
      named("2", "Zucker"),
      named("3", "Öl"),
    ]),
    [`GET ${path}/places`]: Response.json([
      { ...kitchen, id: "o", name: "Office" },
      { ...kitchen, id: "z", name: "Zelt" },
      { ...kitchen, id: "a", name: "Ärmel" },
    ]),
  });
  renderItems();

  expect(await names()).toEqual(["Milk", "Öl", "Zucker"]);
  expect(await screen.findAllByText("Ärmel, Office, Zelt")).toHaveLength(3);
  const options = screen.getAllByRole("option").map((option) => option.textContent);
  expect(options).toEqual(["All places", "Ärmel", "Office", "Zelt"]);
});

it("finds items by a part of the name, by place and by being low", async () => {
  fakeBff(everything);
  renderItems();
  await screen.findByRole("option", { name: "Kitchen" });

  await userEvent.type(screen.getByRole("searchbox", { name: "Search" }), " milk");
  expect(await names()).toEqual(["Oat Milk"]);

  // Found however the spaces were typed.
  await userEvent.type(screen.getByRole("searchbox"), "  ");
  await userEvent.clear(screen.getByRole("searchbox"));
  await userEvent.type(screen.getByRole("searchbox"), "oat  milk");
  expect(await names()).toEqual(["Oat Milk"]);

  await userEvent.clear(screen.getByRole("searchbox"));
  await userEvent.selectOptions(screen.getByRole("combobox", { name: "Place" }), "Kitchen");
  expect(await names()).toEqual(["Dish soap", "Oat Milk"]);

  await userEvent.click(screen.getByRole("checkbox", { name: "Low only" }));
  expect(await names()).toEqual(["Dish soap"]);

  await userEvent.selectOptions(screen.getByRole("combobox", { name: "Place" }), "Bathroom");
  expect(screen.getByText("Nothing found.")).toBeInTheDocument();
});

it("leads to the places, also a viewer", async () => {
  fakeBff(everything);
  renderItems("VIEWER");
  expect(await screen.findByRole("link", { name: "Places" })).toHaveAttribute(
    "href",
    `/households/${apartment.id}/places`,
  );
});

it("says so when there are no items yet", async () => {
  fakeBff({ ...everything, [`GET ${path}/items`]: Response.json([]) });
  renderItems();
  expect(await screen.findByText("No items yet.")).toBeInTheDocument();
});

it.each<[Role, number]>([
  ["VIEWER", 0],
  ["MEMBER", 1],
  ["ADMIN", 1],
  ["OWNER", 1],
])("offers a %s to add items: %i", async (role, links) => {
  fakeBff(everything);
  renderItems(role);
  await names();
  expect(screen.queryAllByRole("link", { name: "Add item" })).toHaveLength(links);
});

it("says so when the items cannot be loaded", async () => {
  fakeBff({ ...everything, [`GET ${path}/items`]: offline });
  renderItems();
  expect(await screen.findByRole("alert")).toHaveTextContent("The server could not be reached.");
  expect(screen.queryByText("Loading…")).not.toBeInTheDocument();
});

it("loads again when the person comes back to the browser tab", async () => {
  fakeBff({
    ...everything,
    [`GET ${path}/items`]: inTurn(Response.json([soap]), Response.json([soap, paper])),
  });
  renderItems();
  expect(await names()).toEqual(["Dish soap"]);

  act(() => {
    focusManager.setFocused(false);
    focusManager.setFocused(true);
  });

  expect(await screen.findByRole("link", { name: "Toilet paper" })).toBeInTheDocument();
});
