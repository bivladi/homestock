// The token of an invitation link, /invitation#token=…. Whoever has it can see the invitation, so
// it leaves the address bar at once. The browser keeps it for a day, for all its tabs: a new person
// often confirms their address in another tab than the one that opened the link.

const KEY = "homestock.invitation";
const PREFIX = "#token=";
const KEPT_FOR = 24 * 60 * 60 * 1000;

/** Used when the browser refuses storage. Lost when the page is loaded again. */
let kept: string | null = null;

export function takeTokenFromAddress(): void {
  const { hash, pathname, search } = window.location;
  if (!hash.startsWith(PREFIX)) return;
  // Replaces the entry in the history, so "Back" does not bring the token back.
  window.history.replaceState(window.history.state, "", pathname + search);
  const token = hash.slice(PREFIX.length);
  try {
    localStorage.setItem(KEY, JSON.stringify({ token, until: Date.now() + KEPT_FOR }));
    kept = null;
  } catch {
    kept = token;
  }
}

export function storedToken(): string | null {
  if (kept !== null) return kept;
  try {
    const entry = localStorage.getItem(KEY);
    if (entry === null) return null;
    const token = readable(entry);
    if (token === null) localStorage.removeItem(KEY);
    return token;
  } catch {
    return null;
  }
}

/** With a token, only when it is the stored one: another tab may have opened another invitation. */
export function forgetToken(token?: string): void {
  if (token !== undefined && storedToken() !== token) return;
  kept = null;
  try {
    localStorage.removeItem(KEY);
  } catch {
    // Without storage there is nothing to remove.
  }
}

function readable(entry: string): string | null {
  try {
    const { token, until } = JSON.parse(entry) as { token?: unknown; until?: unknown };
    return typeof token === "string" && typeof until === "number" && Date.now() < until
      ? token
      : null;
  } catch {
    return null;
  }
}
