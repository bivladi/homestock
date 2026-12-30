package dev.homestock.inventory.domain.policy;

import dev.homestock.inventory.domain.enums.ChangeKind;
import dev.homestock.inventory.domain.enums.EntryStatus;
import dev.homestock.inventory.domain.enums.Upkeep;
import dev.homestock.inventory.domain.exception.InvalidEntryException;
import dev.homestock.inventory.domain.model.Entry;
import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ItemDetails;
import org.jspecify.annotations.Nullable;

/** The rules of the "to buy" list: spec 2.4. An open entry is to buy, or on its way. */
public final class ShoppingRules {
  private ShoppingRules() {}

  /**
   * A low item is on the list. What the app added goes away again when the item is no longer low.
   *
   * @param open the open entry of the item
   */
  public static Upkeep upkeep(Item item, @Nullable Entry open) {
    if (open == null) {
      return item.low() ? Upkeep.ADD : Upkeep.KEEP;
    }
    return !item.low() && isFromApp(open) ? Upkeep.REMOVE : Upkeep.KEEP;
  }

  /**
   * The number to offer when ordering or buying, or for what arrives.
   *
   * @return null when the item is not counted
   */
  public static @Nullable Integer suggestion(Item item, Entry entry) {
    var amount = item.amount();
    if (amount == null) {
      return null;
    }
    if (entry.quantity() != null) {
      return entry.quantity();
    }
    return Math.max(1, item.details().minimum() - amount);
  }

  /**
   * Checks how many are ordered or come.
   *
   * @param item null for a text
   * @return null when nobody counts them, whatever was sent
   */
  public static @Nullable Integer quantity(@Nullable Item item, @Nullable Integer sent) {
    if (item == null || item.amount() == null) {
      return null;
    }
    if (sent == null || sent == 0 || !ItemDetails.isInRange(sent)) {
      throw new InvalidEntryException("quantity", "The quantity must be from 1 to 9999.");
    }
    return sent;
  }

  /**
   * Whether a person may take it off the list.
   *
   * @param item null for a text
   */
  public static boolean removable(@Nullable Item item, Entry entry) {
    return entry.status() == EntryStatus.TO_BUY && (item == null || !item.low());
  }

  /**
   * Whether undoing a change brings its entry back. A new entry of the app gives way to it, because
   * it says no more than that the item is low.
   *
   * @param kind how the entry was finished
   * @param open the open entry that the item has by now
   */
  public static boolean reopens(Entry done, ChangeKind kind, @Nullable Entry open) {
    var free = open == null || isFromApp(open);
    return free && (kind == ChangeKind.ARRIVED || done.addedBy() != null);
  }

  private static boolean isFromApp(Entry open) {
    return open.status() == EntryStatus.TO_BUY && open.addedBy() == null;
  }
}
