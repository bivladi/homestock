import { afterEach, expect, it, vi } from "vitest";

import { getHousehold } from "../features/households/householdCalls";
import { fakeBff } from "./testing";

afterEach(() => {
  vi.unstubAllGlobals();
});

it("sends nothing to the network when a page asks after its test has ended", async () => {
  fakeBff({});
  vi.unstubAllGlobals();

  const answer = getHousehold("x").then(
    () => "answered",
    () => "reached the network",
  );
  const waited = new Promise((resolve) => setTimeout(resolve, 200, "nothing sent"));

  expect(await Promise.race([answer, waited])).toBe("nothing sent");
});
