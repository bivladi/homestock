// The words a person sees for a problem the server answered. Every form uses these.

import type { Problem } from "./client";

const messages: Record<string, string> = {
  "version-conflict": "Someone else changed this first. Reload to see the latest version.",
  "not-allowed": "Your role does not allow this.",
  "household-not-found": "This household or member no longer exists for you. Reload the page.",
  "member-not-found": "This household or member no longer exists for you. Reload the page.",
  // The request may have arrived even though the answer did not.
  unreachable:
    "The server could not be reached. Check your connection, then reload the page to see what was saved.",
  // For requests with a key: sending them again is safe.
  "unreachable-try-again": "The server could not be reached. Check your connection and try again.",
  "name-taken": "This name is already in use.",
  "item-not-found": "This item no longer exists.",
  "place-not-found": "This place no longer exists.",
  "none-left": "Nothing is left to use.",
  "not-counted": "This item is not counted any more.",
  "already-undone": "Someone has already undone this.",
  "cannot-undo": "This can no longer be undone.",
  "entry-not-found": "This is no longer on the list.",
  "entry-is-done": "This is no longer on the list.",
  "entry-is-low": "This is low, so it stays on the list.",
  "entry-is-ordered": "Someone has already ordered this.",
  "already-on-list": "This is already on the list.",
  "too-many-entries": "People can add 200 things to the list. Remove one first.",
  "too-many-items": "A household can have 1000 items. Remove one first.",
  "too-many-places": "A household can have 50 places. Remove one first.",
  "invalid-invitation": "Check the email address.",
  "already-member": "This person is already a member.",
  "too-many-invitations": "This household has 20 pending invitations. Revoke one first.",
  "invitation-not-found": "This invitation was already accepted or revoked. Reload the page.",
  "invitation-not-valid": "This invitation is no longer valid.",
  "wrong-account":
    "Your account must have the invited email address, and you must have verified it.",
  "last-owner": "A household needs an owner. Make someone else an owner first.",
};

export function problemMessage(problem: Problem): string {
  return messages[problem.code] ?? "Something went wrong. Try again later.";
}
