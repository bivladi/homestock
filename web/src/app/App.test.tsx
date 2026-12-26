import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, expect, it, vi } from "vitest";

import { browser } from "../shared/api";
import { forgetToken, storedToken } from "../features/invitations/invitationToken";
import { App } from "./App";
import { anna, apartment, fakeBff, offline } from "../testing/testing";

beforeEach(() => {
  vi.spyOn(browser, "go").mockImplementation(() => undefined);
  window.history.pushState({}, "", "/");
  localStorage.clear();
  forgetToken();
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

it("offers to sign in when nobody is signed in", async () => {
  fakeBff({ "GET /api/me": new Response(null, { status: 401 }) });

  render(<App />);

  const link = await screen.findByRole("link", { name: "Sign in" });
  expect(link).toHaveAttribute("href", "/oauth2/authorization/homestock?returnTo=%2F");
  expect(screen.getByRole("heading", { name: "Homestock" })).toBeInTheDocument();
});

it("shows the invitation page to someone signed out, without the token in the address", async () => {
  window.history.pushState({}, "", "/invitation#token=abc");
  fakeBff({ "GET /api/me": new Response(null, { status: 401 }) });

  render(<App />);

  const link = await screen.findByRole("link", { name: "Sign in" });
  expect(link).toHaveAttribute("href", "/oauth2/authorization/homestock?returnTo=%2Finvitation");
  expect(screen.getByText(/You have an invitation/)).toBeInTheDocument();
  expect(window.location.hash).toBe("");
});

it("takes the token out of the address even when the server cannot be reached", async () => {
  window.history.pushState({}, "", "/invitation#token=abc");
  fakeBff({ "GET /api/me": offline });

  render(<App />);

  expect(await screen.findByRole("alert")).toBeInTheDocument();
  expect(window.location.hash).toBe("");
  expect(storedToken()).toBe("abc");
});

it("shows the invitation page to someone signed in", async () => {
  window.history.pushState({}, "", "/invitation");
  fakeBff({ "GET /api/me": Response.json(anna) });

  render(<App />);

  expect(
    await screen.findByText("Open the link from your invitation email again."),
  ).toBeInTheDocument();
});

it("shows the signed-in user's own name and their households", async () => {
  fakeBff({
    "GET /api/me": Response.json(anna),
    "GET /api/households": Response.json([{ id: apartment.id, name: "Apartment", role: "OWNER" }]),
  });

  render(<App />);

  expect(await screen.findByText("Anna Adams")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Sign out" })).toBeInTheDocument();
  expect(await screen.findByRole("link", { name: "Apartment" })).toBeInTheDocument();
  expect(screen.queryByRole("link", { name: "Sign in" })).not.toBeInTheDocument();
});

it("opens the page in the address", async () => {
  window.history.pushState({}, "", `/households/${apartment.id}`);
  fakeBff({
    "GET /api/me": Response.json(anna),
    [`GET /api/households/${apartment.id}`]: Response.json(apartment),
  });

  render(<App />);

  expect(await screen.findByRole("heading", { name: "Apartment" })).toBeInTheDocument();
});

it("signs out", async () => {
  const fetchMock = fakeBff({
    "GET /api/me": Response.json(anna),
    "GET /api/households": Response.json([]),
    "POST /logout": new Response(null, { status: 202, headers: { Location: "/" } }),
  });
  render(<App />);

  await userEvent.click(await screen.findByRole("button", { name: "Sign out" }));

  expect(fetchMock).toHaveBeenLastCalledWith(
    "/logout",
    expect.objectContaining({ method: "POST" }),
  );
  expect(browser.go).toHaveBeenCalledWith("/");
});

it("signing out forgets the invitation, so the next person does not see it", async () => {
  window.history.pushState({}, "", "/invitation#token=abc");
  fakeBff({
    "GET /api/me": Response.json(anna),
    "POST /api/invitations/preview": new Response(null, { status: 500 }),
    "POST /logout": new Response(null, { status: 202, headers: { Location: "/" } }),
  });
  render(<App />);

  await userEvent.click(await screen.findByRole("button", { name: "Sign out" }));

  expect(browser.go).toHaveBeenCalledWith("/");
  expect(storedToken()).toBeNull();
});

it("says so when the BFF fails", async () => {
  fakeBff({ "GET /api/me": new Response(null, { status: 500 }) });

  render(<App />);

  expect(await screen.findByText("Something went wrong. Try again later.")).toBeInTheDocument();
  expect(screen.queryByRole("link", { name: "Sign in" })).not.toBeInTheDocument();
});
