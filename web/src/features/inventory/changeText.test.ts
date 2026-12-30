import { expect, it } from "vitest";

import { usedPaper } from "../../testing/testing";
import { changeText } from "./changeText";
import type { Change } from "./inventoryCalls";

function text(change: Partial<Change>): string {
  const { id, itemId, itemName, itemRemoved, at, undone, undoable } = usedPaper;
  const rest = { id, itemId, itemName, itemRemoved, at, undone, undoable };
  return changeText({ ...rest, type: "ADDED", userName: "Anna", ...change });
}

it.each<[Partial<Change>, string]>([
  [{ type: "ADDED", amountDifference: 8, amountAfter: 8 }, "Anna added Toilet paper, 8 there"],
  [{ type: "ADDED" }, "Anna added Toilet paper"],
  [{ type: "USED", amountDifference: -1, amountAfter: 7 }, "Anna used 1 Toilet paper, 7 left"],
  [{ type: "USED", amountDifference: -3, amountAfter: 0 }, "Anna used 3 Toilet paper, 0 left"],
  [
    { type: "CORRECTED", amountDifference: -3, amountAfter: 5 },
    "Anna corrected Toilet paper from 8 to 5",
  ],
  [
    { type: "CORRECTED", amountDifference: 5, amountAfter: 5, counting: true },
    "Anna started counting Toilet paper, 5 there",
  ],
  [
    { type: "CORRECTED", amountDifference: -7, counting: false },
    "Anna stopped counting Toilet paper",
  ],
  [{ type: "RUNNING_LOW", runningLow: true }, "Anna marked Toilet paper as running low"],
  [
    { type: "RUNNING_LOW", runningLow: false, amountAfter: 4 },
    "Anna marked Toilet paper as not running low",
  ],
  [
    { type: "UNDO", amountDifference: 1, amountAfter: 8 },
    "Anna undid a change of Toilet paper, 8 left",
  ],
  [{ type: "UNDO", runningLow: false }, "Anna undid a change of Toilet paper"],
  [
    { type: "BOUGHT", amountDifference: 8, amountAfter: 9, runningLow: false },
    "Anna bought 8 Toilet paper, 9 left",
  ],
  [{ type: "BOUGHT", runningLow: false }, "Anna bought Toilet paper"],
  [
    { type: "ARRIVED", amountDifference: 8, amountAfter: 9 },
    "Anna received 8 Toilet paper, 9 left",
  ],
  [{ type: "ARRIVED" }, "Anna received Toilet paper"],
  [{ type: "REMOVED", amountAfter: 4 }, "Anna removed Toilet paper"],
])("says what happened: %j", (change, expected) => {
  expect(text(change)).toBe(expected);
});
