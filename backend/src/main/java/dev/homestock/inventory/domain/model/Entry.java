package dev.homestock.inventory.domain.model;

import dev.homestock.inventory.domain.enums.EntryStatus;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Something to buy: an item, or a text for what the household does not track.
 *
 * @param itemId null when there is a text
 * @param quantity how many were ordered, and in the end came. Null when that is not known
 * @param addedBy null when the app added it, because the item is low
 * @param orderedBy stays when the order has arrived, so that undoing that can bring it back
 */
public record Entry(
    UUID id,
    @Nullable UUID itemId,
    @Nullable String text,
    EntryStatus status,
    @Nullable Integer quantity,
    @Nullable UUID addedBy,
    @Nullable UUID orderedBy,
    long version) {}
