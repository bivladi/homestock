import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import { browser, client, signInUrl } from "./client";

const fetchMock = vi.fn<typeof fetch>();

function sentRequest(): Request {
  const request = fetchMock.mock.calls[0]?.[0];
  if (!(request instanceof Request)) {
    throw new Error("No request was sent");
  }
  return request;
}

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

describe("signInUrl", () => {
  it("names the page to return to", () => {
    expect(signInUrl("/households/1?tab=members")).toBe(
      "/oauth2/authorization/homestock?returnTo=%2Fhouseholds%2F1%3Ftab%3Dmembers",
    );
  });
});

describe("client", () => {
  it("adds the CSRF header to changes", async () => {
    fetchMock.mockResolvedValue(Response.json({}, { status: 201 }));

    await client.POST("/api/households", {
      body: { name: "Home", timezone: "Europe/Berlin", currency: "EUR" },
    });

    expect(sentRequest().method).toBe("POST");
    expect(sentRequest().headers.get("X-XSRF-TOKEN")).toBe("token+value");
  });

  it("sends no CSRF header with a read", async () => {
    fetchMock.mockResolvedValue(Response.json([]));

    await client.GET("/api/households");

    expect(sentRequest().headers.has("X-XSRF-TOKEN")).toBe(false);
    expect(sentRequest().credentials).toBe("same-origin");
  });

  it("sends the user to sign in when the session has expired, and back here afterwards", async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 401 }));

    await client.GET("/api/households");

    expect(browser.go).toHaveBeenCalledWith(signInUrl("/households/1?tab=members"));
  });
});
