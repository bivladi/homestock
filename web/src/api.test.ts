import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { browser, getMe, signOut } from "./api";

const fetchMock = vi.fn<typeof fetch>();

beforeEach(() => {
  vi.stubGlobal("fetch", fetchMock);
  vi.spyOn(browser, "go").mockImplementation(() => undefined);
  document.cookie = "XSRF-TOKEN=token%2Bvalue; path=/";
  window.history.pushState({}, "", "/households/1?tab=members");
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  fetchMock.mockReset();
});

describe("getMe", () => {
  it("returns the signed-in user", async () => {
    const me = { id: "1", name: "Anna Adams", email: "anna@example.com", client: "homestock-bff" };
    fetchMock.mockResolvedValue(Response.json(me));

    await expect(getMe()).resolves.toEqual(me);
    const request = fetchMock.mock.calls[0]?.[0];
    expect(request).toBeInstanceOf(Request);
    expect(new URL((request as Request).url).pathname).toBe("/api/me");
  });

  it("returns null when nobody is signed in, without leaving the page", async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 401 }));

    await expect(getMe()).resolves.toBeNull();
    expect(browser.go).not.toHaveBeenCalled();
  });

  it("fails on any other answer", async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 500 }));

    await expect(getMe()).rejects.toThrow();
  });
});

describe("signOut", () => {
  it("asks the BFF to sign out and then goes to Keycloak's sign-out page", async () => {
    const keycloak =
      "http://localhost:8081/realms/homestock/protocol/openid-connect/logout?id_token_hint=x";
    fetchMock.mockResolvedValue(
      new Response(null, { status: 202, headers: { Location: keycloak } }),
    );

    await signOut();

    const [path, init] = fetchMock.mock.calls[0] ?? [];
    expect(path).toBe("/logout");
    expect(init?.method).toBe("POST");
    expect(new Headers(init?.headers).get("X-XSRF-TOKEN")).toBe("token+value");
    expect(browser.go).toHaveBeenCalledWith(keycloak);
  });

  it("goes to the home page when the BFF names no sign-out page", async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 401 }));

    await signOut();

    expect(browser.go).toHaveBeenCalledWith("/");
  });
});
