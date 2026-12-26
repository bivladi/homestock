import { afterEach, beforeEach, expect, it, vi } from "vitest";

import { forgetToken, storedToken, takeTokenFromAddress } from "./invitationToken";

beforeEach(() => {
  localStorage.clear();
  forgetToken();
});

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
  window.history.replaceState(null, "", "/");
});

it("moves the token from the address to the storage of all tabs", () => {
  window.history.pushState({ key: "router" }, "", "/invitation?x=1#token=abc_-9");
  const entries = window.history.length;

  takeTokenFromAddress();

  expect(storedToken()).toBe("abc_-9");
  expect(window.location.href).toBe("http://localhost:3000/invitation?x=1");
  // The entry is replaced, so "Back" does not bring the token back, and the router keeps its state.
  expect(window.history.length).toBe(entries);
  expect(window.history.state).toEqual({ key: "router" });
});

it("keeps the stored token when the address has none", () => {
  window.history.pushState(null, "", "/invitation#token=first");
  takeTokenFromAddress();

  takeTokenFromAddress();

  expect(storedToken()).toBe("first");
});

it("forgets a token after a day", () => {
  vi.useFakeTimers({ toFake: ["Date"], now: new Date("2027-01-01T10:00:00Z") });
  window.history.pushState(null, "", "/invitation#token=first");
  takeTokenFromAddress();

  vi.setSystemTime(new Date("2027-01-02T09:59:59Z"));
  expect(storedToken()).toBe("first");

  vi.setSystemTime(new Date("2027-01-02T10:00:00Z"));
  expect(storedToken()).toBeNull();
  expect(localStorage.getItem("homestock.invitation")).toBeNull();
});

it.each(["abc", "null", "{}", '{"token":1,"until":9e15}', '{"token":"abc"}'])(
  "ignores %s, which it cannot read",
  (entry) => {
    localStorage.setItem("homestock.invitation", entry);

    expect(storedToken()).toBeNull();
  },
);

it("forgets only the token it is given", () => {
  window.history.pushState(null, "", "/invitation#token=second");
  takeTokenFromAddress();

  forgetToken("first");
  expect(storedToken()).toBe("second");

  forgetToken("second");
  expect(storedToken()).toBeNull();
});

it("works until the next reload when the browser refuses storage", () => {
  for (const method of ["getItem", "setItem", "removeItem"] as const) {
    vi.spyOn(Storage.prototype, method).mockImplementation(() => {
      throw new DOMException("denied", "SecurityError");
    });
  }
  window.history.pushState(null, "", "/invitation#token=first");

  takeTokenFromAddress();

  expect(window.location.hash).toBe("");
  expect(storedToken()).toBe("first");
  forgetToken();
  expect(storedToken()).toBeNull();
});

it("replaces an older token", () => {
  window.history.pushState(null, "", "/invitation#token=first");
  takeTokenFromAddress();
  window.history.pushState(null, "", "/invitation#token=second");
  takeTokenFromAddress();

  expect(storedToken()).toBe("second");
});

it("forgets the token", () => {
  window.history.pushState(null, "", "/invitation#token=first");
  takeTokenFromAddress();

  forgetToken();

  expect(storedToken()).toBeNull();
});
