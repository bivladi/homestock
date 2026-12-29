import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Link, MemoryRouter, Route, Routes } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import type { Role } from "../../shared/permissions";
import { Members } from "./Members";
import {
  anna,
  apartment,
  fakeBff,
  later,
  membersWith,
  offline,
  problem,
  sentBodies,
} from "../../testing/testing";

afterEach(() => {
  vi.unstubAllGlobals();
});

const path = `/api/households/${apartment.id}/members`;

function renderMembers(myRole: Role) {
  render(
    <MemoryRouter initialEntries={["/households/x"]}>
      <Link to="/other">Other</Link>
      <Routes>
        <Route path="/" element={<p>Home page</p>} />
        <Route path="/other" element={<p>Other page</p>} />
        <Route
          path="/households/x"
          element={<Members household={{ ...apartment, role: myRole }} me={anna} />}
        />
      </Routes>
    </MemoryRouter>,
  );
}

function row(name: string) {
  return screen.getByRole("listitem", { name });
}

it("lists the members with their roles, the caller marked", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json(membersWith("OWNER", { name: "Ben Brown", role: "MEMBER" })),
  });

  renderMembers("OWNER");

  expect(await screen.findByRole("heading", { name: "Members" })).toBeInTheDocument();
  const items = screen.getAllByRole("listitem").map((item) => item.textContent);
  expect(items[0]).toContain("Anna Adams (you)");
  expect(items[0]).toContain("OWNER");
  expect(items[1]).toContain("Ben Brown");
  expect(items[1]).toContain("MEMBER");
});

it("sorts members by role, then by name as people do", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json(
      membersWith(
        "OWNER",
        { name: "Zoe", role: "MEMBER" },
        { name: "Özlem", role: "MEMBER" },
        { name: "Adam", role: "VIEWER" },
      ),
    ),
  });
  renderMembers("OWNER");
  await screen.findByRole("listitem", { name: "Zoe" });
  const shown = screen.getAllByRole("listitem").map((item) => item.textContent);
  expect(shown.map((text) => /Anna|Özlem|Zoe|Adam/.exec(text)?.[0])).toEqual([
    "Anna",
    "Özlem",
    "Zoe",
    "Adam",
  ]);
});

it.each<Role>(["VIEWER", "MEMBER"])("shows a %s no controls but Leave", async (role) => {
  fakeBff({
    [`GET ${path}`]: Response.json(membersWith(role, { name: "Olivia Owner", role: "OWNER" })),
  });

  renderMembers(role);

  expect(await screen.findByText("Olivia Owner")).toBeInTheDocument();
  expect(screen.queryByRole("combobox")).not.toBeInTheDocument();
  expect(screen.queryByRole("button", { name: /^Remove/ })).not.toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Leave household" })).toBeInTheDocument();
});

it("shows an admin controls only for members and viewers, offering those roles", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json(
      membersWith(
        "ADMIN",
        { name: "Olivia Owner", role: "OWNER" },
        { name: "Adam Admin", role: "ADMIN" },
        { name: "Ben Brown", role: "MEMBER" },
        { name: "Cleo Clark", role: "VIEWER" },
      ),
    ),
  });

  renderMembers("ADMIN");

  await screen.findByText("Ben Brown");
  for (const name of ["Anna Adams", "Olivia Owner", "Adam Admin"]) {
    expect(within(row(name)).queryByRole("combobox")).not.toBeInTheDocument();
    expect(within(row(name)).queryByRole("button")).not.toBeInTheDocument();
  }
  for (const name of ["Ben Brown", "Cleo Clark"]) {
    const select = within(row(name)).getByRole("combobox", { name: `Role of ${name}` });
    const options = within(select)
      .getAllByRole("option")
      .map((option) => option.textContent);
    expect(options).toEqual(["MEMBER", "VIEWER"]);
    expect(within(row(name)).getByRole("button", { name: `Remove ${name}` })).toBeInTheDocument();
  }
});

it("shows an owner controls for everyone else, offering every role", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json(
      membersWith(
        "OWNER",
        { name: "Adam Admin", role: "ADMIN" },
        { name: "Ben Brown", role: "MEMBER" },
      ),
    ),
  });

  renderMembers("OWNER");

  await screen.findByText("Ben Brown");
  expect(within(row("Anna Adams")).queryByRole("combobox")).not.toBeInTheDocument();
  const options = within(within(row("Adam Admin")).getByRole("combobox"))
    .getAllByRole("option")
    .map((option) => option.textContent);
  expect(options).toEqual(["OWNER", "ADMIN", "MEMBER", "VIEWER"]);
  expect(within(row("Ben Brown")).getByRole("button", { name: "Remove Ben Brown" })).toBeVisible();
});

it("saves a new role", async () => {
  const ben = { userId: "u2", name: "Ben Brown", role: "VIEWER", joinedAt: "2026-12-01T10:00:00Z" };
  const fetchMock = fakeBff({
    [`GET ${path}`]: Response.json(membersWith("OWNER", { name: "Ben Brown", role: "MEMBER" })),
    [`PATCH ${path}/u2`]: Response.json(ben),
  });
  renderMembers("OWNER");

  await userEvent.selectOptions(
    await screen.findByRole("combobox", { name: "Role of Ben Brown" }),
    "VIEWER",
  );

  expect(await sentBodies(fetchMock, `PATCH ${path}/u2`)).toEqual([{ role: "VIEWER" }]);
  expect(await within(row("Ben Brown")).findByText("Saved.")).toBeInTheDocument();
  expect(within(row("Ben Brown")).getByRole("combobox")).toHaveValue("VIEWER");
});

it("asks before removing, and removes", async () => {
  const fetchMock = fakeBff({
    [`GET ${path}`]: Response.json(membersWith("OWNER", { name: "Ben Brown", role: "MEMBER" })),
    [`DELETE ${path}/u2`]: new Response(null, { status: 204 }),
  });
  renderMembers("OWNER");

  await userEvent.click(await screen.findByRole("button", { name: "Remove Ben Brown" }));
  expect(screen.getByText("Remove Ben Brown?")).toBeInTheDocument();
  await userEvent.click(screen.getByRole("button", { name: "Cancel" }));
  expect(fetchMock).not.toHaveBeenCalledWith(
    expect.objectContaining({ method: "DELETE" }),
    undefined,
  );
  await userEvent.click(screen.getByRole("button", { name: "Remove Ben Brown" }));
  await userEvent.click(screen.getByRole("button", { name: "Remove" }));

  await vi.waitFor(() => {
    expect(screen.queryByText("Ben Brown")).not.toBeInTheDocument();
  });
});

it("asks before leaving, then goes home", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json(membersWith("MEMBER", { name: "Olivia Owner", role: "OWNER" })),
    [`DELETE ${path}/${anna.id}`]: new Response(null, { status: 204 }),
  });
  renderMembers("MEMBER");

  await userEvent.click(await screen.findByRole("button", { name: "Leave household" }));
  expect(screen.getByText("Leave Apartment?")).toBeInTheDocument();
  await userEvent.click(screen.getByRole("button", { name: "Leave" }));

  expect(await screen.findByText("Home page")).toBeInTheDocument();
});

it("tells the last owner why they cannot leave", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json(membersWith("OWNER")),
    [`DELETE ${path}/${anna.id}`]: problem(409, "last-owner", "A household needs an owner."),
  });
  renderMembers("OWNER");

  await userEvent.click(await screen.findByRole("button", { name: "Leave household" }));
  await userEvent.click(screen.getByRole("button", { name: "Leave" }));

  expect(await screen.findByRole("alert")).toHaveTextContent(
    "A household needs an owner. Make someone else an owner first.",
  );
  expect(screen.queryByText("Home page")).not.toBeInTheDocument();
});

it("says the member is gone instead of something went wrong", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json(membersWith("OWNER", { name: "Ben Brown", role: "MEMBER" })),
    [`DELETE ${path}/u2`]: problem(404, "member-not-found", "Not a member."),
  });
  renderMembers("OWNER");

  await userEvent.click(await screen.findByRole("button", { name: "Remove Ben Brown" }));
  await userEvent.click(screen.getByRole("button", { name: "Remove" }));

  expect(await screen.findByRole("alert")).toHaveTextContent(
    "This household or member no longer exists for you. Reload the page.",
  );
});

it("moves focus into the leave question and back to the button on Cancel", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json(membersWith("MEMBER", { name: "Olivia Owner", role: "OWNER" })),
  });
  renderMembers("MEMBER");

  await userEvent.click(await screen.findByRole("button", { name: "Leave household" }));

  const question = screen.getByRole("group", { name: "Leave Apartment?" });
  expect(within(question).getByRole("button", { name: "Cancel" })).toHaveFocus();
  await userEvent.keyboard("{Enter}");
  expect(screen.getByRole("button", { name: "Leave household" })).toHaveFocus();
});

it("moves focus into the remove question and back to its button on Cancel", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json(membersWith("OWNER", { name: "Ben Brown", role: "MEMBER" })),
  });
  renderMembers("OWNER");

  await userEvent.click(await screen.findByRole("button", { name: "Remove Ben Brown" }));

  const question = screen.getByRole("group", { name: "Remove Ben Brown?" });
  expect(within(question).getByRole("button", { name: "Cancel" })).toHaveFocus();
  await userEvent.keyboard("{Enter}");
  expect(screen.getByRole("button", { name: "Remove Ben Brown" })).toHaveFocus();
});

const unreachable = "The server could not be reached.";
const ownerAndBen = membersWith("OWNER", { name: "Ben Brown", role: "MEMBER" });

it("says so when the member list cannot be loaded", async () => {
  fakeBff({ [`GET ${path}`]: offline });

  renderMembers("OWNER");

  expect(await screen.findByRole("alert")).toHaveTextContent(unreachable);
  expect(screen.queryByText("Loading…")).not.toBeInTheDocument();
});

it("says so when a role change or removal cannot reach the server", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json(ownerAndBen),
    [`PATCH ${path}/u2`]: offline,
    [`DELETE ${path}/u2`]: offline,
  });
  renderMembers("OWNER");
  const select = await screen.findByRole("combobox", { name: "Role of Ben Brown" });

  await userEvent.selectOptions(select, "VIEWER");
  expect(await screen.findByRole("alert")).toHaveTextContent(unreachable);
  expect(select).toBeEnabled();
  expect(select).toHaveValue("MEMBER");

  await userEvent.click(screen.getByRole("button", { name: "Remove Ben Brown" }));
  expect(screen.getByRole("alert")).toBeInTheDocument();
  await userEvent.click(screen.getByRole("button", { name: "Remove" }));
  expect(await screen.findByRole("alert")).toHaveTextContent(unreachable);
  expect(row("Ben Brown")).toBeInTheDocument();
});

it("allows no second change to a member while one is being saved", async () => {
  const change = later(Response.json({ ...ownerAndBen[1], role: "VIEWER" }));
  fakeBff({
    [`GET ${path}`]: Response.json([
      ...ownerAndBen,
      { ...ownerAndBen[1], userId: "u3", name: "Cleo Clark" },
    ]),
    [`PATCH ${path}/u2`]: change.answer,
  });
  renderMembers("OWNER");
  const select = await screen.findByRole("combobox", { name: "Role of Ben Brown" });

  await userEvent.selectOptions(select, "VIEWER");

  expect(select).toBeDisabled();
  expect(select).toHaveValue("VIEWER");
  expect(screen.getByRole("button", { name: "Remove Ben Brown" })).toBeDisabled();
  expect(screen.getByRole("combobox", { name: "Role of Cleo Clark" })).toBeEnabled();
  // A browser takes focus away from a disabled control; jsdom does not.
  select.blur();
  change.release();
  expect(await within(row("Ben Brown")).findByText("Saved.")).toBeInTheDocument();
  expect(select).toBeEnabled();
  await vi.waitFor(() => {
    expect(select).toHaveFocus();
  });
});

it("leaves focus where the person moved it while a change was being saved", async () => {
  const change = later(Response.json({ ...ownerAndBen[1], role: "VIEWER" }));
  fakeBff({ [`GET ${path}`]: Response.json(ownerAndBen), [`PATCH ${path}/u2`]: change.answer });
  renderMembers("OWNER");
  await userEvent.selectOptions(
    await screen.findByRole("combobox", { name: "Role of Ben Brown" }),
    "VIEWER",
  );
  screen.getByRole("button", { name: "Leave household" }).focus();

  change.release();

  expect(await within(row("Ben Brown")).findByText("Saved.")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Leave household" })).toHaveFocus();
});

it("moves focus to the heading after a removal", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json(ownerAndBen),
    [`DELETE ${path}/u2`]: new Response(null, { status: 204 }),
  });
  renderMembers("OWNER");

  await userEvent.click(await screen.findByRole("button", { name: "Remove Ben Brown" }));
  await userEvent.click(screen.getByRole("button", { name: "Remove" }));

  await vi.waitFor(() => {
    expect(screen.getByRole("heading", { name: "Members" })).toHaveFocus();
  });
  expect(screen.queryByText("Ben Brown")).not.toBeInTheDocument();
});

it("moves focus back to the button when removing or leaving is refused", async () => {
  fakeBff({
    [`GET ${path}`]: Response.json(ownerAndBen),
    [`DELETE ${path}/u2`]: problem(403, "not-allowed", "No."),
    [`DELETE ${path}/${anna.id}`]: problem(409, "last-owner", "No."),
  });
  renderMembers("OWNER");

  await userEvent.click(await screen.findByRole("button", { name: "Remove Ben Brown" }));
  await userEvent.click(screen.getByRole("button", { name: "Remove" }));
  await vi.waitFor(() => {
    expect(screen.getByRole("button", { name: "Remove Ben Brown" })).toHaveFocus();
  });

  await userEvent.click(screen.getByRole("button", { name: "Leave household" }));
  await userEvent.click(screen.getByRole("button", { name: "Leave" }));
  await vi.waitFor(() => {
    expect(screen.getByRole("button", { name: "Leave household" })).toHaveFocus();
  });
});

it("does not go home after leaving when the person has already moved on", async () => {
  const left = later(new Response(null, { status: 204 }));
  fakeBff({
    [`GET ${path}`]: Response.json(membersWith("MEMBER")),
    [`DELETE ${path}/${anna.id}`]: left.answer,
  });
  renderMembers("MEMBER");
  await userEvent.click(await screen.findByRole("button", { name: "Leave household" }));
  await userEvent.click(screen.getByRole("button", { name: "Leave" }));
  await userEvent.click(screen.getByRole("link", { name: "Other" }));

  left.release();

  await new Promise((resolve) => setTimeout(resolve, 20));
  expect(screen.getByText("Other page")).toBeInTheDocument();
});
