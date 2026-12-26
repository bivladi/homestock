// Talks to the BFF only. The BFF holds the tokens; the browser holds a session cookie.
// The types come from contracts/openapi.yaml: run `pnpm generate` after changing it.

import createClient, { type Middleware } from "openapi-fetch";

import type { components, paths } from "../generated/api";

export type Problem = components["schemas"]["Problem"];

/** Leaving the page. Tests replace it. */
export const browser = {
  go: (url: string): void => {
    window.location.assign(url);
  },
};

export function signInUrl(returnTo: string): string {
  return `/oauth2/authorization/homestock?returnTo=${encodeURIComponent(returnTo)}`;
}

function currentPage(): string {
  return window.location.pathname + window.location.search;
}

/** The BFF sets this cookie, and expects it back in a header with every change. */
export function csrfToken(): string | undefined {
  const cookie = document.cookie.split("; ").find((part) => part.startsWith("XSRF-TOKEN="));
  return cookie === undefined ? undefined : decodeURIComponent(cookie.slice("XSRF-TOKEN=".length));
}

const csrf: Middleware = {
  onRequest({ request }) {
    const token = csrfToken();
    if (!["GET", "HEAD"].includes(request.method) && token !== undefined) {
      request.headers.set("X-XSRF-TOKEN", token);
    }
    return request;
  },
};

/** When the session has expired, the user signs in again and comes back to this page. */
const signInAgain: Middleware = {
  onResponse({ response }) {
    if (response.status === 401) {
      browser.go(signInUrl(currentPage()));
    }
    return response;
  },
};

function newClient() {
  return createClient<paths>({
    // An absolute address, because requests are built before fetch sees them.
    baseUrl: window.location.origin,
    credentials: "same-origin",
    // Looked up on every call rather than once, so tests can replace it.
    fetch: (request) => globalThis.fetch(request),
  });
}

/** For calls where a 401 only means that nobody is signed in. */
export const anonymousClient = newClient();
anonymousClient.use(csrf);

/** For every other call. */
export const client = newClient();
client.use(csrf, signInAgain);
