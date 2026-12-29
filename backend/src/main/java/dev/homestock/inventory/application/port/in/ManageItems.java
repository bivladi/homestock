package dev.homestock.inventory.application.port.in;

import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ItemChanges;
import dev.homestock.inventory.domain.model.NewItem;
import java.util.List;
import java.util.UUID;

/** What a person can do with the items of a household. The first argument is who asks. */
public interface ManageItems {
  /** Sorted by name. */
  List<Item> list(UUID userId, UUID householdId);

  Item get(UUID userId, UUID householdId, UUID itemId);

  /**
   * Adds an item, once for each key.
   *
   * @param key chosen by the caller. The same key again adds nothing and returns the item it added
   */
  Item add(UUID userId, UUID householdId, UUID key, NewItem item);

  /** Changes the item if it still has the given version. Changing nothing keeps the version. */
  Item change(UUID userId, UUID householdId, UUID itemId, long version, ItemChanges changes);

  void remove(UUID userId, UUID householdId, UUID itemId);
}
