package dev.homestock.inventory.domain.model;

import dev.homestock.inventory.domain.exception.InvalidItemException;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What a person changes about an item. Null leaves a value as it is.
 *
 * @param unit an empty text removes it
 * @param placeIds all places of the item from now on
 * @param amount how many there really are. Starts counting an item that is not counted
 * @param counted false stops counting. True alone is for an item that is counted already
 * @param runningLow whether the item has the mark from now on
 */
public record ItemChanges(
    @Nullable String name,
    @Nullable String unit,
    @Nullable Integer minimum,
    @Nullable Set<UUID> placeIds,
    @Nullable Integer amount,
    @Nullable Boolean counted,
    @Nullable Boolean runningLow) {

  public ItemChanges {
    if (amount != null) {
      ItemDetails.requireInRange("amount", amount);
      if (Boolean.FALSE.equals(counted)) {
        throw new InvalidItemException("amount", "An item that is not counted has no amount.");
      }
    }
  }

  public ItemDetails appliedTo(ItemDetails details) {
    return new ItemDetails(
        Objects.requireNonNullElse(name, details.name()),
        unit == null ? details.unit() : unit,
        Objects.requireNonNullElse(minimum, details.minimum()));
  }
}
