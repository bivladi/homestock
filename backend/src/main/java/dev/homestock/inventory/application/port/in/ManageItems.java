package dev.homestock.inventory.application.port.in;

import dev.homestock.inventory.application.port.in.command.AddItem;
import dev.homestock.inventory.application.port.in.command.ChangeItem;
import dev.homestock.inventory.application.port.in.view.ItemView;
import java.util.List;
import java.util.UUID;

/** What a person can do with the items of a household. The first argument is who asks. */
public interface ManageItems {
  /** Sorted by name. */
  List<ItemView> list(UUID userId, UUID householdId);

  ItemView get(UUID userId, UUID householdId, UUID itemId);

  /**
   * Adds an item, once for each key.
   *
   * @param key chosen by the caller. The same key again adds nothing and returns the item it added
   */
  ItemView add(UUID userId, UUID householdId, UUID key, AddItem item);

  /**
   * Changes the item if it still has the version the change is based on. Changing nothing keeps the
   * version.
   */
  ItemView change(UUID userId, UUID householdId, UUID itemId, ChangeItem changes);

  void remove(UUID userId, UUID householdId, UUID itemId);
}
