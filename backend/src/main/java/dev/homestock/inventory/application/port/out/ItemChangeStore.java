package dev.homestock.inventory.application.port.out;

import dev.homestock.inventory.domain.enums.ChangeKind;
import dev.homestock.inventory.domain.model.Effect;
import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ItemChange;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Keeps who did what to an item. Changes are only added. Every call needs a transaction. */
public interface ItemChangeStore {
  /** The item that was added with this key, which may be removed by now. */
  Optional<UUID> itemAddedWith(UUID householdId, UUID key);

  void added(UUID householdId, Item item, UUID userId, UUID key);

  /**
   * @param item as it is after the change
   */
  void record(UUID householdId, Item item, ChangeKind kind, Effect effect, UUID userId);

  /**
   * For what was bought or has arrived.
   *
   * @param item as it is after the change
   * @param entryId the entry of the list that this finishes
   */
  void recordReceived(
      UUID householdId, Item item, ChangeKind kind, Effect effect, UUID userId, UUID entryId);

  /**
   * For a change that a person sends with a key.
   *
   * @param item as it is after the change
   * @param undoes the change that this one reverses
   * @return the id of the new change
   */
  UUID recordOnce(
      UUID householdId,
      Item item,
      ChangeKind kind,
      Effect effect,
      UUID userId,
      UUID key,
      @Nullable UUID undoes);

  /** The change that was made with this key. */
  Optional<ItemChange> findByKey(UUID householdId, UUID key);

  /** Only the id of the item, for locking it before anything else is read. */
  Optional<UUID> itemOf(UUID householdId, UUID changeId);

  Optional<ItemChange> find(UUID householdId, UUID changeId);

  /** Newest first. */
  List<ItemChange> list(UUID householdId, @Nullable UUID itemId, @Nullable UUID before, int limit);

  void removed(UUID householdId, Item item, UUID userId);

  /** For deleting the household. */
  void removeAll(UUID householdId);
}
