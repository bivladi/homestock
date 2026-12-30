package dev.homestock.inventory.application.port.out;

import dev.homestock.inventory.domain.model.Entry;
import java.util.Optional;
import java.util.UUID;

/**
 * Keeps the "to buy" list. Every call needs a running transaction. Whoever touches the entry of an
 * item holds the lock of that item.
 */
public interface EntryStore {
  /** The entry of the item that is to buy or on its way. There is at most one. */
  Optional<Entry> open(UUID householdId, UUID itemId);

  /** Adds an entry that nobody asked for. */
  void addForLowItem(UUID householdId, UUID itemId);

  void remove(UUID entryId);
}
