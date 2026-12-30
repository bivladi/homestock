package dev.homestock.inventory.application.port.in;

import dev.homestock.inventory.domain.enums.EntryStatus;
import dev.homestock.inventory.domain.model.ListEntry;
import dev.homestock.inventory.domain.model.NewEntry;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What a household has to buy, and what is on its way. The first argument is who asks. Items that
 * are low appear on the list, and leave it, without a call here.
 */
public interface ManageShoppingList {
  /**
   * Oldest first, without what is done.
   *
   * @param status only this part of the list. Null for both
   */
  List<ListEntry> list(UUID userId, UUID householdId, @Nullable EntryStatus status);

  /** Also finds what is done. */
  ListEntry get(UUID userId, UUID householdId, UUID entryId);

  /**
   * Adds something that is not on the list.
   *
   * @param key chosen by the caller. The same key again adds nothing and returns the first entry,
   *     as long as that exists
   */
  ListEntry add(UUID userId, UUID householdId, UUID key, NewEntry entry);

  /**
   * Orders, buys, lets an order arrive, or puts it back, which the new status and the old one say
   * together. Whatever comes home is added to its item.
   *
   * @param version the one this is based on
   * @param quantity needed for a counted item that is ordered or comes home
   */
  ListEntry change(
      UUID userId,
      UUID householdId,
      UUID entryId,
      long version,
      EntryStatus status,
      @Nullable Integer quantity);

  /** For what nobody needs. An order, and an item that is low, stay. */
  void remove(UUID userId, UUID householdId, UUID entryId);
}
