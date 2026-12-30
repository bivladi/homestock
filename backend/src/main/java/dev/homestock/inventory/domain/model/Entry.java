package dev.homestock.inventory.domain.model;

import dev.homestock.inventory.domain.enums.EntryStatus;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Something to buy: an item, or a text for what the household does not track.
 *
 * @param itemId null when there is a text
 * @param quantity how many were ordered. Null when nobody said, or nothing is ordered
 * @param addedBy null when the app added it, because the item is low
 * @param orderedBy stays when the order has arrived, as do the quantity and the time, so that
 *     undoing the arrival brings it back as it was
 */
public record Entry(
    UUID id,
    @Nullable UUID itemId,
    @Nullable String text,
    EntryStatus status,
    @Nullable Integer quantity,
    @Nullable UUID addedBy,
    @Nullable UUID orderedBy,
    @Nullable Instant orderedAt,
    long version) {

  /**
   * On its way. Whoever ordered it first stays the one, also when the quantity changes. The time is
   * as exact as the database keeps it, so that it is the same when it is read again.
   */
  public Entry ordered(@Nullable Integer newQuantity, UUID userId, Instant now) {
    return status == EntryStatus.ORDERED
        ? with(status, newQuantity, addedBy, orderedBy, orderedAt)
        : with(
            EntryStatus.ORDERED, newQuantity, addedBy, userId, now.truncatedTo(ChronoUnit.MICROS));
  }

  /**
   * To buy again.
   *
   * @param by who added it from now on
   */
  public Entry putBack(@Nullable UUID by) {
    return with(EntryStatus.TO_BUY, null, by, null, null);
  }

  public Entry done() {
    return with(EntryStatus.DONE, quantity, addedBy, orderedBy, orderedAt);
  }

  /** As it was before it was done. */
  public Entry reopened() {
    var before = orderedBy == null ? EntryStatus.TO_BUY : EntryStatus.ORDERED;
    return with(before, quantity, addedBy, orderedBy, orderedAt);
  }

  private Entry with(
      EntryStatus newStatus,
      @Nullable Integer newQuantity,
      @Nullable UUID newAddedBy,
      @Nullable UUID newOrderedBy,
      @Nullable Instant newOrderedAt) {
    return new Entry(
        id, itemId, text, newStatus, newQuantity, newAddedBy, newOrderedBy, newOrderedAt, version);
  }
}
