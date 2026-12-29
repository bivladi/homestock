import type { Item } from "./inventoryCalls";

export function amountText({ amount, unit }: Item): string {
  if (amount === undefined) return "not counted";
  return unit === undefined ? String(amount) : `${String(amount)} ${unit}`;
}
