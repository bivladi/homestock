import type { Entry } from "./inventoryCalls";

const DAY = 24 * 60 * 60 * 1000;

/** Days between two moments as a calendar shows them, however long the days were. */
function daysBetween(from: Date, to: Date): number {
  const day = (at: Date) => Date.UTC(at.getFullYear(), at.getMonth(), at.getDate());
  return Math.round((day(to) - day(from)) / DAY);
}

function when(at: string, now: Date): string {
  const days = daysBetween(new Date(at), now);
  if (days <= 0) return "today";
  return days === 1 ? "yesterday" : `${String(days)} days ago`;
}

/** Why something is on the list, or who ordered it and when. */
export function entryText(entry: Entry, now = new Date()): string {
  const { status, amount, minimum, low, addedBy, quantity, orderedBy, orderedAt } = entry;
  if (status !== "TO_BUY") {
    return [
      ...(quantity === undefined ? [] : [String(quantity)]),
      ...(orderedBy === undefined ? [] : [`ordered by ${orderedBy}`]),
      ...(orderedAt === undefined ? [] : [when(orderedAt, now)]),
    ].join(", ");
  }
  if (low) {
    return amount !== undefined && minimum !== undefined && amount < minimum
      ? `${String(amount)} left, minimum ${String(minimum)}`
      : "running low";
  }
  return addedBy === undefined ? "" : `added by ${addedBy}`;
}
