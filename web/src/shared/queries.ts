// Reading from the server with TanStack Query: it loads again when somebody comes back to the
// browser tab, and after a change that names what became old.

import { QueryClient } from "@tanstack/react-query";

import type { Problem } from "./client";
import { problemMessage } from "./problems";
import type { Result } from "./result";

/** The server's Problem as an error, because a query fails by throwing. */
export class ProblemError extends Error {
  constructor(readonly problem: Problem) {
    super(problem.code);
  }
}

export function unwrap<T>(result: Result<T>): T {
  if (result.ok) return result.data;
  throw new ProblemError(result.problem);
}

/** The words for a query that failed. */
export function failureMessage(error: Error): string {
  return problemMessage(
    error instanceof ProblemError
      ? error.problem
      : { title: "Unexpected", status: 0, code: "unexpected" },
  );
}

export function newQueryClient(): QueryClient {
  return new QueryClient({
    // Fails at once, also when the browser is offline: the person sees why and decides.
    defaultOptions: { queries: { retry: false, networkMode: "always" } },
  });
}
