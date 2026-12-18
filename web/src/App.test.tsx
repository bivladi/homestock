import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, expect, it, vi } from "vitest";

import { browser } from "./api";
import { App } from "./App";

const fetchMock = vi.fn<typeof fetch>();

beforeEach(() => {
  vi.stubGlobal("fetch", fetchMock);
  vi.spyOn(browser, "go").mockImplementation(() => undefined);
  window.history.pushState({}, "", "/");
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  fetchMock.mockReset();
});

it("offers to sign in when nobody is signed in", async () => {
  fetchMock.mockResolvedValue(new Response(null, { status: 401 }));

  render(<App />);

  const link = await screen.findByRole("link", { name: "Sign in" });
  expect(link).toHaveAttribute("href", "/oauth2/authorization/homestock?returnTo=%2F");
  expect(screen.getByRole("heading", { name: "Homestock" })).toBeInTheDocument();
});

it("shows the signed-in user's own name", async () => {
  fetchMock.mockResolvedValue(
    Response.json({
      id: "1",
      name: "Anna Adams",
      email: "anna@example.com",
      client: "homestock-bff",
    }),
  );

  render(<App />);

  expect(await screen.findByText("Signed in as Anna Adams")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Sign out" })).toBeInTheDocument();
  expect(screen.queryByRole("link", { name: "Sign in" })).not.toBeInTheDocument();
});

it("signs out", async () => {
  fetchMock.mockResolvedValueOnce(
    Response.json({
      id: "1",
      name: "Anna Adams",
      email: "anna@example.com",
      client: "homestock-bff",
    }),
  );
  fetchMock.mockResolvedValueOnce(new Response(null, { status: 202, headers: { Location: "/" } }));
  render(<App />);

  await userEvent.click(await screen.findByRole("button", { name: "Sign out" }));

  expect(fetchMock).toHaveBeenLastCalledWith(
    "/logout",
    expect.objectContaining({ method: "POST" }),
  );
});

it("says so when the BFF fails", async () => {
  fetchMock.mockResolvedValue(new Response(null, { status: 500 }));

  render(<App />);

  expect(await screen.findByText("Something went wrong. Try again later.")).toBeInTheDocument();
  expect(screen.queryByRole("link", { name: "Sign in" })).not.toBeInTheDocument();
});
