// The words a person sees for a problem the server answered. Every form uses these.

import type { Problem } from "./client";

const messages: Record<string, string> = {
  "version-conflict": "Someone else changed this household. Reload to see the latest version.",
  "not-allowed": "Your role does not allow this.",
  "household-not-found": "This household or member no longer exists for you. Reload the page.",
  "member-not-found": "This household or member no longer exists for you. Reload the page.",
  "last-owner": "A household needs an owner. Make someone else an owner first.",
};

export function problemMessage(problem: Problem): string {
  return messages[problem.code] ?? "Something went wrong. Try again later.";
}
