package dev.homestock.inventory.domain.model;

import dev.homestock.inventory.domain.enums.ChangeKind;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Something that happened to an item, as people see it.
 *
 * @param itemName the name it has now, or had when it was removed
 * @param userName who did it. They may have left the household
 * @param amountAfter null when the item was not counted afterwards
 * @param undoes the change that this one reversed
 * @param entryId the entry of the list that this one finished, unless that was removed
 * @param undone somebody has reversed this one
 */
public record ItemChange(
    UUID id,
    ChangeKind kind,
    UUID itemId,
    String itemName,
    boolean itemRemoved,
    String userName,
    Instant at,
    Effect effect,
    @Nullable Integer amountAfter,
    @Nullable UUID undoes,
    @Nullable UUID entryId,
    boolean undone) {

  /** Whether it is worth offering. Undoing can still be refused, which depends on the item. */
  public boolean undoable() {
    return !undone
        && !itemRemoved
        && switch (kind) {
          case USED, CORRECTED, RUNNING_LOW, BOUGHT, ARRIVED -> true;
          case ADDED, UNDO, REMOVED -> false;
        };
  }
}
