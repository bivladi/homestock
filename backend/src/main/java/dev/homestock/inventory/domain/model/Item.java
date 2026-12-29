package dev.homestock.inventory.domain.model;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Something a household keeps.
 *
 * @param amount in whole things. Null when the item is not counted
 * @param runningLow somebody marked the item as low, whatever its amount
 */
public record Item(
    UUID id,
    ItemDetails details,
    @Nullable Integer amount,
    boolean runningLow,
    Set<UUID> placeIds,
    long version) {

  /** Time to buy more. An item that is not counted is low only when somebody marked it. */
  public boolean low() {
    return runningLow || (amount != null && amount < details.minimum());
  }

  /** The version stays: whoever keeps the item counts it up. */
  public Item after(Effect effect) {
    var newAmount = amount;
    if (Boolean.FALSE.equals(effect.counting())) {
      newAmount = null;
    } else if (effect.difference() != null) {
      newAmount = Objects.requireNonNullElse(amount, 0) + effect.difference();
    }
    return new Item(
        id,
        details,
        newAmount,
        Objects.requireNonNullElse(effect.runningLow(), runningLow),
        placeIds,
        version);
  }
}
