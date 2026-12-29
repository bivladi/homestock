package dev.homestock.inventory.domain.model;

import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Something a household keeps.
 *
 * @param amount in whole things. Null when the item is not counted
 */
public record Item(
    UUID id, ItemDetails details, @Nullable Integer amount, Set<UUID> placeIds, long version) {

  /** Time to buy more. An item that is not counted is never low by itself. */
  public boolean low() {
    return amount != null && amount < details.minimum();
  }
}
