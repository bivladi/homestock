package dev.homestock.inventory.application.port.out;

import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ItemDetails;
import dev.homestock.inventory.domain.model.NewItem;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Keeps items. Removed ones are never returned. Every call needs a running transaction, and a
 * change needs the household locked first.
 */
public interface ItemStore {
  /** Sorted by name. */
  List<Item> listOf(UUID householdId);

  Optional<Item> find(UUID householdId, UUID itemId);

  /** The id of the item with this name, in upper or lower case. */
  Optional<UUID> findByName(UUID householdId, String name);

  long count(UUID householdId);

  Item add(UUID householdId, NewItem item);

  /** Counts the version up. */
  Item change(UUID itemId, ItemDetails details, Set<UUID> placeIds);

  void remove(UUID itemId);
}
