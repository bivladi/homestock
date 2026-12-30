package dev.homestock.inventory.application.port.in;

import dev.homestock.inventory.application.port.in.view.ChangePageView;
import dev.homestock.inventory.application.port.in.view.ChangeView;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Using items, undoing changes, and seeing what happened in a household. The first argument is who
 * asks. Correcting an amount and marking an item are in {@link ManageItems}.
 */
public interface RecordChanges {
  /**
   * Takes some of an item away, once for each key.
   *
   * @param key chosen by the caller. The same key again changes nothing and returns the first
   *     change
   */
  ChangeView use(UUID userId, UUID householdId, UUID key, UUID itemId, int quantity);

  /** Reverses a change, whoever made it. The key works as for {@link #use}. */
  ChangeView undo(UUID userId, UUID householdId, UUID key, UUID changeId);

  ChangeView get(UUID userId, UUID householdId, UUID changeId);

  /**
   * Newest first, 50 at a time.
   *
   * @param itemId only changes of this item, which may be removed by now. Null for all
   * @param before only changes older than this one. Null to start with the newest
   */
  ChangePageView list(UUID userId, UUID householdId, @Nullable UUID itemId, @Nullable UUID before);
}
