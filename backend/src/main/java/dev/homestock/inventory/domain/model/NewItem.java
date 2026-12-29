package dev.homestock.inventory.domain.model;

import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * An item that a person adds.
 *
 * @param amount null when the item is not counted
 */
public record NewItem(ItemDetails details, @Nullable Integer amount, Set<UUID> placeIds) {
  public NewItem {
    if (amount != null) {
      ItemDetails.requireInRange("amount", amount);
    }
  }
}
