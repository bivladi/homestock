import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";

import type { Role } from "../../shared/permissions";
import { apartment, fakeBff, later, offline, problem, sentBodies } from "../../testing/testing";
import { Invitations } from "./Invitations";

const path = `/api/households/${apartment.id}/invitations`;
const DAY = 24 * 60 * 60 * 1000;

afterEach(() => {
  vi.unstubAllGlobals();
});

function invitation(email: string, role: Role, days = 7) {
  return {
    id: `i-${email.split("@")[0] ?? ""}`,
    email,
    role,
    invitedBy: "Olivia",
    // A minute less, as when the page shows an invitation a moment after it was sent.
    expiresAt: new Date(Date.now() + days * DAY - 60_000).toISOString(),
  };
}

function renderInvitations(role: Role) {
  render(<Invitations household={{ ...apartment, role }} />);
}

function row(email: string) {
  return screen.getByRole("listitem", { name: email });
}

async function invite(email: string, role?: Role) {
  await userEvent.type(await screen.findByRole("textbox", { name: "Email" }), email);
  if (role !== undefined) {
    await userEvent.selectOptions(screen.getByRole("combobox", { name: "Role" }), role);
  }
  await userEvent.click(screen.getByRole("button", { name: "Invite" }));
}

it.each<Role>(["VIEWER", "MEMBER"])("shows nothing to a %s and asks for nothing", (role) => {
  const fetchMock = fakeBff({});

  renderInvitations(role);

  expect(screen.queryByRole("heading")).not.toBeInTheDocument();
  expect(fetchMock).not.toHaveBeenCalled();
});

it.each<[Role, string[]]>([
  ["ADMIN", ["MEMBER", "VIEWER"]],
  ["OWNER", ["OWNER", "ADMIN", "MEMBER", "VIEWER"]],
])("lets an %s invite as %s", async (role, roles) => {
  fakeBff({ [`GET ${path}`]: Response.json([]) });

  renderInvitations(role);

  const select = await screen.findByRole("combobox", { name: "Role" });
  expect(
    within(select)
      .getAllByRole("option")
      .map((option) => option.textContent),
  ).toEqual(roles);
  // Never more rights than meant by accident.
  expect(select).toHaveValue("MEMBER");
  expect(await screen.findByText("No pending invitations.")).toBeInTheDocument();
});

it("sending adds it to the list", async () => {
  const fetchMock = fakeBff({
    [`GET ${path}`]: Response.json([invitation("ben@example.com", "VIEWER")]),
    [`POST ${path}`]: Response.json(invitation("kim@example.com", "VIEWER"), { status: 201 }),
  });
  renderInvitations("OWNER");
  await screen.findByText("ben@example.com");

  await invite("Kim@example.com", "VIEWER");

  expect(await screen.findByRole("status")).toHaveTextContent("Invited kim@example.com.");
  const items = screen.getAllByRole("listitem").map((item) => item.textContent);
  expect(items[0]).toContain("kim@example.com");
  expect(items[1]).toContain("ben@example.com");
  expect(screen.getByRole("textbox", { name: "Email" })).toHaveValue("");
  expect(await sentBodies(fetchMock, `POST ${path}`)).toEqual([
    { email: "Kim@example.com", role: "VIEWER" },
  ]);
});

it("shows only the new one when it replaces another to the same address", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json([invitation("kim@example.com", "VIEWER", 2)]),
    [`POST ${path}`]: Response.json(
      { ...invitation("kim@example.com", "MEMBER"), id: "i-new" },
      { status: 201 },
    ),
  });
  renderInvitations("OWNER");
  await screen.findByText("kim@example.com");

  await invite("kim@example.com");

  expect(await screen.findByRole("status")).toBeInTheDocument();
  expect(screen.getAllByRole("listitem")).toHaveLength(1);
  expect(row("kim@example.com")).toHaveTextContent("MEMBER, 7 days");
});

it("shows the days left", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json([
      invitation("kim@example.com", "VIEWER", 5),
      invitation("ben@example.com", "MEMBER", 1),
    ]),
  });

  renderInvitations("ADMIN");

  await screen.findByText("kim@example.com");
  expect(row("kim@example.com")).toHaveTextContent("VIEWER, 5 days");
  expect(row("ben@example.com")).toHaveTextContent(/MEMBER, 1 day(?!s)/);
});

it("revoking removes it", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json([
      invitation("kim@example.com", "VIEWER"),
      invitation("ben@example.com", "MEMBER"),
    ]),
    [`DELETE ${path}/i-kim`]: new Response(null, { status: 204 }),
  });
  renderInvitations("OWNER");

  await userEvent.click(
    await screen.findByRole("button", { name: "Revoke invitation to kim@example.com" }),
  );

  await vi.waitFor(() => {
    expect(screen.queryByText("kim@example.com")).not.toBeInTheDocument();
  });
  expect(row("ben@example.com")).toBeInTheDocument();
  // The button is gone, so the focus goes where the list starts.
  await vi.waitFor(() => {
    expect(screen.getByRole("heading", { name: "Pending invitations" })).toHaveFocus();
  });
});

it("shows an admin no Revoke for an invitation as admin or owner", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json([
      invitation("kim@example.com", "ADMIN"),
      invitation("ben@example.com", "MEMBER"),
    ]),
  });

  renderInvitations("ADMIN");

  await screen.findByText("kim@example.com");
  expect(within(row("kim@example.com")).queryByRole("button")).not.toBeInTheDocument();
  expect(within(row("ben@example.com")).getByRole("button")).toBeInTheDocument();
});

it.each([
  ["already-member", "This person is already a member."],
  ["too-many-invitations", "This household has 20 pending invitations. Revoke one first."],
])("explains %s and keeps what was typed", async (code, message) => {
  fakeBff({ [`GET ${path}`]: Response.json([]), [`POST ${path}`]: problem(409, code, "x") });
  renderInvitations("OWNER");

  await invite("kim@example.com");

  expect(await screen.findByRole("alert")).toHaveTextContent(message);
  expect(screen.getByRole("textbox", { name: "Email" })).toHaveValue("kim@example.com");
});

it("shows a wrong address next to the field", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json([]),
    [`POST ${path}`]: problem(400, "invalid-invitation", "This is not a valid email.", "email"),
  });
  renderInvitations("OWNER");

  await invite("kim");

  const email = screen.getByRole("textbox", { name: "Email" });
  await vi.waitFor(() => {
    expect(email).toHaveAccessibleDescription("This is not a valid email.");
  });
  expect(email).toHaveAttribute("aria-invalid", "true");
});

it("asks for an address without calling the server", async () => {
  const fetchMock = fakeBff({ [`GET ${path}`]: Response.json([]) });
  renderInvitations("OWNER");

  await userEvent.click(await screen.findByRole("button", { name: "Invite" }));

  expect(screen.getByRole("textbox", { name: "Email" })).toHaveAccessibleDescription(
    "Enter an email address.",
  );
  expect(await sentBodies(fetchMock, `POST ${path}`)).toEqual([]);
});

it("says so when the invitation to revoke is gone", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json([invitation("kim@example.com", "VIEWER")]),
    [`DELETE ${path}/i-kim`]: problem(404, "invitation-not-found", "x"),
  });
  renderInvitations("OWNER");

  await userEvent.click(await screen.findByRole("button", { name: /^Revoke/ }));

  expect(await screen.findByRole("alert")).toHaveTextContent(
    "This invitation was already accepted or revoked. Reload the page.",
  );
});

it("says so when the list cannot be loaded, and still lets the person invite", async () => {
  fakeBff({ [`GET ${path}`]: offline });

  renderInvitations("OWNER");

  expect(await screen.findByRole("alert")).toHaveTextContent("The server could not be reached.");
  expect(screen.getByRole("button", { name: "Invite" })).toBeEnabled();
});

it.each([
  [
    "the email field after sending",
    Response.json(invitation("kim@example.com", "MEMBER"), { status: 201 }),
    "status",
    "textbox",
    "Email",
  ],
  [
    "the email field after a refused address",
    problem(400, "invalid-invitation", "This is not a valid email.", "email"),
    undefined,
    "textbox",
    "Email",
  ],
  [
    "Invite after another failure",
    problem(409, "already-member", "x"),
    "alert",
    "button",
    "Invite",
  ],
])("moves the focus to %s", async (_, response, message, role, name) => {
  const answer = later(response);
  fakeBff({ [`GET ${path}`]: Response.json([]), [`POST ${path}`]: answer.answer });
  renderInvitations("OWNER");
  await invite("kim@example.com");

  // A browser takes focus away from a disabled control; jsdom does not.
  screen.getByRole("button", { name: "Invite" }).blur();
  answer.release();

  await (message === undefined
    ? screen.findByText("This is not a valid email.")
    : screen.findByRole(message));
  // The focus moves just after the message appears.
  await vi.waitFor(() => {
    expect(screen.getByRole(role, { name })).toHaveFocus();
  });
});

it("leaves the focus where the person moved it while sending", async () => {
  const answer = later(Response.json(invitation("kim@example.com", "MEMBER"), { status: 201 }));
  fakeBff({ [`GET ${path}`]: Response.json([]), [`POST ${path}`]: answer.answer });
  renderInvitations("OWNER");
  await invite("kim@example.com");

  screen.getByRole("combobox", { name: "Role" }).focus();
  answer.release();

  expect(await screen.findByRole("status")).toBeInTheDocument();
  expect(screen.getByRole("combobox", { name: "Role" })).toHaveFocus();
});

it("sends once while the server has not answered", async () => {
  const answer = later(Response.json(invitation("kim@example.com", "MEMBER"), { status: 201 }));
  const fetchMock = fakeBff({
    [`GET ${path}`]: Response.json([]),
    [`POST ${path}`]: answer.answer,
  });
  renderInvitations("OWNER");
  await invite("kim@example.com");

  expect(screen.getByRole("button", { name: "Invite" })).toBeDisabled();
  await userEvent.type(screen.getByRole("textbox", { name: "Email" }), "{Enter}");
  answer.release();

  expect(await screen.findByRole("status")).toBeInTheDocument();
  expect(await sentBodies(fetchMock, `POST ${path}`)).toHaveLength(1);
});
