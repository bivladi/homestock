package dev.homestock.inventory.application.port.in.view;

import dev.homestock.inventory.domain.enums.EntryStatus;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * An entry of the "to buy" list. The item is as it is now, and its values are null for a text.
 *
 * @param name of the item, or the text
 * @param low whether the item is low
 * @param quantity how many were ordered. Null when nobody said
 * @param suggestedQuantity what to offer. Null when no quantity is needed
 * @param addedBy a display name. Null when the app added it
 * @param orderedBy a display name
 * @param removable whether it can be taken off the list
 * @param changeId what to undo for taking back that it was bought or arrived
 */
public record EntryView(
    UUID id,
    EntryStatus status,
    String name,
    @Nullable UUID itemId,
    @Nullable String unit,
    @Nullable Integer amount,
    @Nullable Integer minimum,
    boolean low,
    @Nullable Integer quantity,
    @Nullable Integer suggestedQuantity,
    @Nullable String addedBy,
    @Nullable String orderedBy,
    @Nullable Instant orderedAt,
    boolean removable,
    @Nullable UUID changeId,
    long version) {}
