package dev.homestock.inventory.domain.model;

import dev.homestock.inventory.domain.policy.ShoppingRules;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * An entry of the "to buy" list as people see it.
 *
 * @param item as it is now. Null for a text
 */
public record ListEntry(NamedEntry named, @Nullable Item item) {
  public String name() {
    return item == null
        ? Objects.requireNonNull(named.entry().text(), "neither an item nor a text")
        : item.details().name();
  }

  public boolean low() {
    return item != null && item.low();
  }

  public @Nullable Integer suggestedQuantity() {
    return item == null ? null : ShoppingRules.suggestion(item, named.entry());
  }

  public boolean removable() {
    return ShoppingRules.removable(item, named.entry());
  }
}
