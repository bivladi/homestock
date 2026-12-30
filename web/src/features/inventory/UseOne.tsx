import type { Item } from "./inventoryCalls";

/**
 * One tap, one less. Never disabled: the keyboard would lose its place, and whether something is
 * left, the server knows better than an old list.
 */
export function UseOne({ item, onUse }: { item: Item; onUse: (item: Item) => void }) {
  return (
    <button
      type="button"
      className="use-one"
      aria-label={`Use one ${item.name}`}
      onClick={() => {
        onUse(item);
      }}
    >
      −
    </button>
  );
}
