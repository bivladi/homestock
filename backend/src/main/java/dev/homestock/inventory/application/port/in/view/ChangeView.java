package dev.homestock.inventory.application.port.in.view;

import dev.homestock.inventory.domain.enums.ChangeKind;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Something that happened to an item. Null means that the change did not touch it.
 *
 * @param itemName the name it has now, or had when it was removed
 * @param userName who did it. They may have left the household
 * @param amountAfter null when the item was not counted afterwards
 * @param counting true when counting started, false when it stopped
 * @param runningLow true when the item got the mark, false when it lost it
 * @param undoes the change that this one reversed
 * @param undone somebody has reversed this one
 * @param undoable whether it is worth offering. Undoing can still be refused
 */
public record ChangeView(
    UUID id,
    ChangeKind kind,
    UUID itemId,
    String itemName,
    boolean itemRemoved,
    String userName,
    Instant at,
    @Nullable Integer amountDifference,
    @Nullable Integer amountAfter,
    @Nullable Boolean counting,
    @Nullable Boolean runningLow,
    @Nullable UUID undoes,
    boolean undone,
    boolean undoable) {}
