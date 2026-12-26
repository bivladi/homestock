// Sign-in state and sign-out. Calls to the API go through the client in client.ts.

import { anonymousClient, browser, csrfToken } from "./client";
import type { components } from "../generated/api";

export { browser, signInUrl } from "./client";

export type Me = components["schemas"]["Me"];

/** The signed-in user, or null when nobody is signed in. */
export async function getMe(): Promise<Me | null> {
  const { data, response } = await anonymousClient.GET("/api/me");
  if (response.status === 401) {
    return null;
  }
  if (data === undefined) {
    throw new Error(`The BFF answered ${String(response.status)}`);
  }
  return data;
}

/** Ends the Homestock and Keycloak sessions, then goes where the BFF says in Location. */
export async function signOut(): Promise<void> {
  const headers = new Headers();
  const token = csrfToken();
  if (token !== undefined) {
    headers.set("X-XSRF-TOKEN", token);
  }
  // /logout belongs to the BFF, not to the API, so it is not in the contract.
  const response = await fetch("/logout", { method: "POST", headers, credentials: "same-origin" });
  browser.go(response.headers.get("Location") ?? "/");
}
