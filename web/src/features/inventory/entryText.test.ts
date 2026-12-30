import { expect, it } from "vitest";

import { candles, paperOrdered, paperToBuy } from "../../testing/testing";
import { entryText } from "./entryText";
import type { Entry } from "./inventoryCalls";

// Local times, because "yesterday" is about the day where the person is.
const now = new Date(2026, 11, 30, 0, 30);
const daysAgo = (days: number) => new Date(2026, 11, 30 - days, 23, 30).toISOString();
const text = (entry: object) => entryText(entry as Entry, now);

it.each<[string, object]>([
  ["1 left, minimum 2", paperToBuy],
  ["1 left, minimum 2", { ...paperToBuy, addedBy: "Ben" }],
  ["running low", { ...paperToBuy, amount: 5 }],
  ["running low", { ...paperToBuy, amount: undefined }],
  ["added by Ben Brown", candles],
  ["8, ordered by Anna Adams, yesterday", { ...paperOrdered, orderedAt: daysAgo(1) }],
  ["8, ordered by Anna Adams, 3 days ago", { ...paperOrdered, orderedAt: daysAgo(3) }],
  [
    "ordered by Anna Adams, today",
    { ...paperOrdered, quantity: undefined, orderedAt: now.toISOString() },
  ],
  // The clock of this computer is a little behind.
  ["8, ordered by Anna Adams, today", { ...paperOrdered, orderedAt: daysAgo(-1) }],
])("says %s", (expected, entry) => {
  expect(text(entry)).toBe(expected);
});
