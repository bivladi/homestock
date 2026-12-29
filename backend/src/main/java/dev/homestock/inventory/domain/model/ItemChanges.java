package dev.homestock.inventory.domain.model;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What a person changes about an item. Null leaves a value as it is.
 *
 * @param unit an empty text removes it
 * @param placeIds all places of the item from now on
 */
public record ItemChanges(
    @Nullable String name,
    @Nullable String unit,
    @Nullable Integer minimum,
    @Nullable Set<UUID> placeIds) {

  public ItemDetails appliedTo(ItemDetails details) {
    return new ItemDetails(
        Objects.requireNonNullElse(name, details.name()),
        unit == null ? details.unit() : unit,
        Objects.requireNonNullElse(minimum, details.minimum()));
  }
}
