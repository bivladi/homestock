package dev.homestock.inventory.domain.policy;

import dev.homestock.text.VisibleText;
import org.jspecify.annotations.Nullable;

/** The rules for the names of items and places: spec 2.1 and 2.2. */
public final class Names {
  public static final int MAX_LENGTH = 80;

  private Names() {}

  /**
   * What is wrong with a name whose ends are already stripped.
   *
   * @return null when the name is fine
   */
  public static @Nullable String problem(String name) {
    var length = VisibleText.length(name);
    if (length == 0 || length > MAX_LENGTH) {
      return "The name must have 1 to 80 characters.";
    }
    return VisibleText.isOneLine(name) ? null : "The name must be a single line of text.";
  }
}
