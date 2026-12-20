import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router";
import { afterEach, expect, it, vi } from "vitest";

import type { Role } from "./households";
import { Members } from "./Members";
import { anna, apartment, fakeBff, membersWith, problem, sentBodies } from "./testing";

afterEach(() => {
  vi.unstubAllGlobals();
});

const path = `/api/households/${apartment.id}/members`;

function renderMembers(myRole: Role) {
  render(
    <MemoryRouter initialEntries={["/households/x"]}>
      <Routes>
        <Route path="/" element={<p>Home page</p>} />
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
