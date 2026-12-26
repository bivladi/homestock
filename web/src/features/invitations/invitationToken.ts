// The token of an invitation link, /invitation#token=…. Whoever has it can see the invitation, so
// it leaves the address bar at once. This tab keeps it while the person signs in.

const KEY = "homestock.invitation";
const PREFIX = "#token=";

export function takeTokenFromAddress(): void {
  const { hash, pathname, search } = window.location;
  if (!hash.startsWith(PREFIX)) return;
  sessionStorage.setItem(KEY, hash.slice(PREFIX.length));
  // Replaces the entry in the history, so "Back" does not bring the token back.
  window.history.replaceState(window.history.state, "", pathname + search);
}

export function storedToken(): string | null {
  return sessionStorage.getItem(KEY);
}

export function forgetToken(): void {
  sessionStorage.removeItem(KEY);
}
