import { expect, it } from "vitest";

import { failureMessage, ProblemError, unwrap } from "./queries";

it("gives the data, or throws the problem of the server", () => {
  expect(unwrap({ ok: true, data: 5 })).toBe(5);
  const problem = { title: "No", status: 403, code: "not-allowed" };
  expect(() => unwrap({ ok: false, problem })).toThrow(new ProblemError(problem));
});

it("has words for every failure", () => {
  const problem = { title: "No", status: 403, code: "not-allowed" };
  expect(failureMessage(new ProblemError(problem))).toBe("Your role does not allow this.");
  expect(failureMessage(new TypeError("x"))).toBe("Something went wrong. Try again later.");
});
