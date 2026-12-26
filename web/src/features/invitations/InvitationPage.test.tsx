import { act, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { StrictMode } from "react";
import { BrowserRouter, Link, Route, Routes } from "react-router";
import { afterEach, beforeEach, expect, it, vi } from "vitest";

import type { Me } from "../../shared/api";
import {
  anna,
  apartment,
  fakeBff,
  later,
  offline,
  problem,
  sentBodies,
} from "../../testing/testing";
import { InvitationPage } from "./InvitationPage";
import { forgetToken, storedToken, takeTokenFromAddress } from "./invitationToken";

const TOKEN = "t".repeat(43);
const PREVIEW = "POST /api/invitations/preview";
const ACCEPT = "POST /api/invitations/accept";
const kim = { ...anna, id: "u9", name: "Kim", email: "Kim@example.com" };
const preview = {
  householdName: "Apartment",
  role: "MEMBER",
  invitedBy: "Anna",
  email: "kim@example.com",
};
const notValid = () => problem(404, "invitation-not-valid", "This invitation is no longer valid");

beforeEach(() => {
  localStorage.clear();
  forgetToken();
  window.history.pushState(null, "", `/invitation#token=${TOKEN}`);
});

afterEach(() => {
  vi.unstubAllGlobals();
  window.history.replaceState(null, "", "/");
});

/** In strict mode, as main.tsx does: React then runs what should have no side effects twice. */
function renderPage(me: Me | null) {
  render(
    <StrictMode>
      <BrowserRouter>
        <Link to="/">Homestock</Link>
        <Routes>
          <Route path="/invitation" element={<InvitationPage me={me} />} />
          <Route path="/households/:id" element={<p>Household page</p>} />
          <Route path="/" element={<p>Home page</p>} />
        </Routes>
      </BrowserRouter>
    </StrictMode>,
  );
}

it("moves the token out of the address", async () => {
  const fetchMock = fakeBff({ [PREVIEW]: Response.json(preview) });

  renderPage(kim);

  await screen.findByRole("button", { name: "Accept" });
  expect(window.location.href).toBe("http://localhost:3000/invitation");
  expect(storedToken()).toBe(TOKEN);
  expect((await sentBodies(fetchMock, PREVIEW))[0]).toEqual({ token: TOKEN });
});

it("signed out, offers to sign in and return here", () => {
  const fetchMock = fakeBff({});

  renderPage(null);

  expect(screen.getByRole("link", { name: "Sign in" })).toHaveAttribute(
    "href",
    "/oauth2/authorization/homestock?returnTo=%2Finvitation",
  );
  expect(window.location.hash).toBe("");
  expect(storedToken()).toBe(TOKEN);
  expect(fetchMock).not.toHaveBeenCalled();
});

it("shows who invited to what, as what", async () => {
  fakeBff({ [PREVIEW]: Response.json(preview) });

  renderPage(kim);

  expect(await screen.findByText('Anna invited you to "Apartment" as MEMBER')).toBeInTheDocument();
});

it("accepting opens the household and forgets the token", async () => {
  const fetchMock = fakeBff({
    [PREVIEW]: Response.json(preview),
    [ACCEPT]: Response.json({ householdId: apartment.id }),
  });
  renderPage(kim);

  await userEvent.click(await screen.findByRole("button", { name: "Accept" }));

  expect(await screen.findByText("Household page")).toBeInTheDocument();
  expect(window.location.pathname).toBe(`/households/${apartment.id}`);
  expect(storedToken()).toBeNull();
  expect(await sentBodies(fetchMock, ACCEPT)).toEqual([{ token: TOKEN }]);
});

it.each(["preview", "accept"])("says so when it is not valid at %s, and forgets it", async (at) => {
  fakeBff({
    [PREVIEW]: at === "preview" ? notValid() : Response.json(preview),
    [ACCEPT]: notValid(),
  });
  renderPage(kim);

  if (at === "accept") {
    await userEvent.click(await screen.findByRole("button", { name: "Accept" }));
  }

  expect(await screen.findByRole("alert")).toHaveTextContent("This invitation is no longer valid.");
  expect(screen.queryByRole("button", { name: "Accept" })).not.toBeInTheDocument();
  expect(storedToken()).toBeNull();
});

it("says which address to use when signed in with another", async () => {
  fakeBff({ [PREVIEW]: Response.json(preview) });

  renderPage(anna);

  expect(await screen.findByRole("alert")).toHaveTextContent(
    "This invitation is for kim@example.com. Sign out and sign in with that address.",
  );
  expect(screen.queryByRole("button", { name: "Accept" })).not.toBeInTheDocument();
});

it("explains when the server refuses the account", async () => {
  fakeBff({
    [PREVIEW]: Response.json(preview),
    [ACCEPT]: problem(403, "wrong-account", "Another address"),
  });
  renderPage(kim);

  await userEvent.click(await screen.findByRole("button", { name: "Accept" }));

  expect(await screen.findByRole("alert")).toHaveTextContent(
    "Your account must have the invited email address, and you must have verified it.",
  );
});

it("keeps the invitation when the server cannot be reached", async () => {
  fakeBff({ [PREVIEW]: Response.json(preview), [ACCEPT]: offline });
  renderPage(kim);

  await userEvent.click(await screen.findByRole("button", { name: "Accept" }));

  expect(await screen.findByRole("alert")).toHaveTextContent("The server could not be reached.");
  expect(screen.getByRole("button", { name: "Accept" })).toBeEnabled();
  expect(storedToken()).toBe(TOKEN);
});

it("finds the invitation that another tab opened", async () => {
  takeTokenFromAddress();
  // The only storage that tabs do not share.
  sessionStorage.clear();
  fakeBff({ [PREVIEW]: Response.json(preview) });

  renderPage(kim);

  expect(await screen.findByRole("button", { name: "Accept" })).toBeInTheDocument();
});

it("accepting keeps the token of another invitation, opened meanwhile", async () => {
  const answer = later(Response.json({ householdId: apartment.id }));
  fakeBff({ [PREVIEW]: Response.json(preview), [ACCEPT]: answer.answer });
  renderPage(kim);
  await userEvent.click(await screen.findByRole("button", { name: "Accept" }));

  // As another tab does: the storage changes, and this page is not told.
  localStorage.setItem(
    "homestock.invitation",
    JSON.stringify({ token: "other", until: Date.now() + 1000 }),
  );
  answer.release();

  expect(await screen.findByText("Household page")).toBeInTheDocument();
  expect(storedToken()).toBe("other");
});

it("a late answer does not take the person away from another page", async () => {
  const answer = later(Response.json({ householdId: apartment.id }));
  fakeBff({ [PREVIEW]: Response.json(preview), [ACCEPT]: answer.answer });
  renderPage(kim);
  await userEvent.click(await screen.findByRole("button", { name: "Accept" }));

  await userEvent.click(screen.getByRole("link", { name: "Homestock" }));
  answer.release();

  // The answer has arrived once the used token is gone.
  await vi.waitFor(() => {
    expect(storedToken()).toBeNull();
  });
  expect(screen.getByText("Home page")).toBeInTheDocument();
  expect(window.location.pathname).toBe("/");
});

it("gives the focus back to Accept after a failure", async () => {
  const answer = later(problem(500, "unexpected", "x"));
  fakeBff({ [PREVIEW]: Response.json(preview), [ACCEPT]: answer.answer });
  renderPage(kim);
  const accept = await screen.findByRole("button", { name: "Accept" });
  await userEvent.click(accept);

  // A browser takes focus away from a disabled control; jsdom does not.
  accept.blur();
  answer.release();

  expect(await screen.findByRole("alert")).toBeInTheDocument();
  await vi.waitFor(() => {
    expect(accept).toHaveFocus();
  });
});

it("moves the focus to the heading when accepting shows that it is not valid", async () => {
  const answer = later(notValid());
  fakeBff({ [PREVIEW]: Response.json(preview), [ACCEPT]: answer.answer });
  renderPage(kim);
  const accept = await screen.findByRole("button", { name: "Accept" });
  await userEvent.click(accept);

  accept.blur();
  answer.release();

  expect(await screen.findByRole("alert")).toBeInTheDocument();
  await vi.waitFor(() => {
    expect(screen.getByRole("heading", { name: "Invitation" })).toHaveFocus();
  });
});

it("asks for the link when there is no token", () => {
  window.history.replaceState(null, "", "/invitation");
  fakeBff({});

  renderPage(kim);

  expect(screen.getByText("Open the link from your invitation email again.")).toBeInTheDocument();
});

it("takes a second link opened in the same tab", async () => {
  const other = "o".repeat(43);
  const fetchMock = fakeBff({ [PREVIEW]: Response.json(preview) });
  renderPage(kim);
  await screen.findByRole("button", { name: "Accept" });

  // The browser only changes the part after #, and does not load the page again.
  await act(async () => {
    window.location.hash = `#token=${other}`;
    await new Promise((resolve) => setTimeout(resolve, 20));
  });

  expect(window.location.hash).toBe("");
  expect(storedToken()).toBe(other);
  expect((await sentBodies(fetchMock, PREVIEW)).at(-1)).toEqual({ token: other });
});
