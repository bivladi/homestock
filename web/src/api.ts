// Talks to the BFF only. The BFF holds the tokens; the browser holds a session cookie.

export type Me = { id: string; name: string; email: string; client: string };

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
function csrfToken(): string | undefined {
  const cookie = document.cookie.split("; ").find((part) => part.startsWith("XSRF-TOKEN="));
  return cookie === undefined ? undefined : decodeURIComponent(cookie.slice("XSRF-TOKEN=".length));
}

function send(path: string, init: RequestInit = {}): Promise<Response> {
  const headers = new Headers(init.headers);
  const method = (init.method ?? "GET").toUpperCase();
  const token = csrfToken();
  if (!["GET", "HEAD"].includes(method) && token !== undefined) {
    headers.set("X-XSRF-TOKEN", token);
  }
  return fetch(path, { ...init, headers, credentials: "same-origin" });
}

/** A call to the API. When the session has expired, the user signs in again and comes back. */
export async function apiFetch(path: string, init?: RequestInit): Promise<Response> {
  const response = await send(path, init);
  if (response.status === 401) {
    browser.go(signInUrl(currentPage()));
  }
  return response;
}

/** The signed-in user, or null when nobody is signed in. */
export async function getMe(): Promise<Me | null> {
  const response = await send("/api/me");
  if (response.status === 401) {
    return null;
  }
  if (!response.ok) {
    throw new Error(`The BFF answered ${String(response.status)}`);
  }
  return (await response.json()) as Me;
}

/** Ends the Homestock and Keycloak sessions, then goes where the BFF says in Location. */
export async function signOut(): Promise<void> {
  const response = await send("/logout", { method: "POST" });
  browser.go(response.headers.get("Location") ?? "/");
}
