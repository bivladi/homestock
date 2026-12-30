import type { Change } from "./inventoryCalls";

/** One sentence about a change, such as "Anna used 1 Toilet paper, 7 left". */
export function changeText(change: Change): string {
  const { type, userName: who, itemName: what, amountAfter: after, counting, runningLow } = change;
  const difference = change.amountDifference ?? 0;
  const left = after === undefined ? "" : `, ${String(after)} left`;
  const there = after === undefined ? "" : `, ${String(after)} there`;
  switch (type) {
    case "ADDED":
      return `${who} added ${what}${there}`;
    case "USED":
      return `${who} used ${String(-difference)} ${what}${left}`;
    case "CORRECTED":
      if (counting === true) return `${who} started counting ${what}${there}`;
      if (counting === false || after === undefined) return `${who} stopped counting ${what}`;
      return `${who} corrected ${what} from ${String(after - difference)} to ${String(after)}`;
    case "RUNNING_LOW":
      return `${who} marked ${what} as ${runningLow === false ? "not " : ""}running low`;
    case "BOUGHT":
    case "ARRIVED": {
      const verb = type === "BOUGHT" ? "bought" : "received";
      return `${who} ${verb} ${after === undefined ? "" : `${String(difference)} `}${what}${left}`;
    }
    case "UNDO":
      return `${who} undid a change of ${what}${left}`;
    case "REMOVED":
      return `${who} removed ${what}`;
  }
}
