package dev.homestock.inventory.application.port.out;

import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.NewItem;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Keeps items. Removed ones are never returned. Every call needs a running transaction. A change
 * needs the item from {@link #lock}, and one of anything but the amount needs the household locked
 * before that.
 */
public interface ItemStore {
  /** Sorted by name. */
  List<Item> listOf(UUID householdId);

  Optional<Item> find(UUID householdId, UUID itemId);

  /**
   * The item as it is now. Until the transaction ends, nobody else changes it. Do not read the item
   * in the same transaction before this: it would come back as it was then.
   */
  Optional<Item> lock(UUID householdId, UUID itemId);

  /** The id of the item with this name, in upper or lower case. */
  Optional<UUID> findByName(UUID householdId, String name);

  long count(UUID householdId);

  Item add(UUID householdId, NewItem item);

  /**
   * Keeps everything of a changed item but its version. That counts up by one, unless only the
   * amount is new.
   */
  Item save(Item item);

  void remove(UUID itemId);

  /** Locks every item, also removed ones, until the transaction ends. */
  void lockAll(UUID householdId);

  /** For deleting the household, after everything that refers to its items. */
  void removeAll(UUID householdId);
}
