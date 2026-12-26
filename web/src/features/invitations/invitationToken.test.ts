import { afterEach, beforeEach, expect, it } from "vitest";

import { forgetToken, storedToken, takeTokenFromAddress } from "./invitationToken";

beforeEach(() => {
  sessionStorage.clear();
});

afterEach(() => {
  window.history.replaceState(null, "", "/");
});

it("moves the token from the address to the session storage", () => {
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
