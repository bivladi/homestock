package dev.homestock.inventory.domain.model;

import dev.homestock.inventory.domain.exception.InvalidItemException;
import dev.homestock.inventory.domain.policy.Names;
import dev.homestock.text.VisibleText;
import org.jspecify.annotations.Nullable;

/**
 * What people decide about an item, checked against spec 2.1. The name is tidy ({@link
 * VisibleText#tidy}), and the unit has no spaces at either end.
 *
 * @param unit the word after the amount, such as "rolls". Null without one
 * @param minimum the item is low when there is less of it
 */
public record ItemDetails(String name, @Nullable String unit, int minimum) {
  public static final int PRESET_MINIMUM = 2;
  private static final int MAX_UNIT_LENGTH = 20;
  private static final int MAX_NUMBER = 9999;

  public ItemDetails {
    name = VisibleText.tidy(name);
    var problem = Names.problem(name);
    if (problem != null) {
      throw new InvalidItemException("name", problem);
    }
    unit = checkedUnit(unit);
    requireInRange("minimum", minimum);
  }

  static void requireInRange(String field, int number) {
    if (!isInRange(number)) {
      throw new InvalidItemException(field, "The " + field + " must be from 0 to 9999.");
    }
  }

  /** For amounts and minimums. */
  public static boolean isInRange(int number) {
    return number >= 0 && number <= MAX_NUMBER;
  }

  private static @Nullable String checkedUnit(@Nullable String unit) {
    var stripped = unit == null ? "" : VisibleText.strip(unit);
    if (VisibleText.length(stripped) > MAX_UNIT_LENGTH) {
      throw new InvalidItemException("unit", "The unit can have up to 20 characters.");
    }
    if (!VisibleText.isOneLine(stripped)) {
      throw new InvalidItemException("unit", "The unit must be a single line of text.");
    }
    return stripped.isEmpty() ? null : stripped;
  }
}
