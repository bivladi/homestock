// What every call returns: the data, or the Problem the server answered.

import type { Problem } from "./client";

export type Result<T> = { ok: true; data: T } | { ok: false; problem: Problem };

/** Turns an openapi-fetch answer into a Result. An answer without a Problem body gets one. */
function result<T>(answer: { data?: T; error?: unknown; response: Response }): Result<T> {
  if (answer.data !== undefined) {
    return { ok: true, data: answer.data };
  }
  const error = answer.error;
  if (typeof error === "object" && error !== null && "code" in error) {
    return { ok: false, problem: error as Problem };
  }
  const status = answer.response.status;
  return { ok: false, problem: { title: "Unexpected answer", status, code: "unexpected" } };
}

/** Waits for the answer. A request that got none, for example offline, is a Problem too. */
export async function send<T>(
  request: Promise<{ data?: T; error?: unknown; response: Response }>,
): Promise<Result<T>> {
  try {
    return result(await request);
  } catch {
    return { ok: false, problem: { title: "No answer", status: 0, code: "unreachable" } };
  }
}

/** For a DELETE. Success has no body, which would otherwise look like an unexpected answer. */
export function withoutBody(answer: { error?: unknown; response: Response }) {
  return { ...answer, data: answer.response.ok ? null : undefined };
}
