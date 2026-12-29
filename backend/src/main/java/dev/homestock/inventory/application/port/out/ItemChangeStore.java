package dev.homestock.inventory.application.port.out;

import dev.homestock.inventory.domain.enums.ChangeKind;
import dev.homestock.inventory.domain.model.Effect;
import dev.homestock.inventory.domain.model.Item;
import java.util.Optional;
import java.util.UUID;

/** Keeps who did what to an item. Changes are only added. Every call needs a transaction. */
public interface ItemChangeStore {
  /** The item that was added with this key, which may be removed by now. */
  Optional<UUID> itemAddedWith(UUID householdId, UUID key);

  void added(UUID householdId, Item item, UUID userId, UUID key);

  /**
   * @param item as it is after the change
   */
  void record(UUID householdId, Item item, ChangeKind kind, Effect effect, UUID userId);

  void removed(UUID householdId, Item item, UUID userId);
}
