package dev.homestock.inventory.domain.policy;

import dev.homestock.text.VisibleText;
import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.Nullable;

/** The rules for the names of items and places: spec 2.1 and 2.2. */
public final class Names {
  public static final int MAX_LENGTH = 80;

  /**
   * For names with hundreds of accents on one letter. The database refuses to index about 2700
   * bytes. 80 emoji of a family of four have 2000.
   */
  private static final int MAX_BYTES = 2000;

  private Names() {}

  /**
   * What is wrong with a name whose ends are already stripped.
   *
   * @return null when the name is fine
   */
  public static @Nullable String problem(String name) {
    return problem("name", name);
  }

  /**
   * The same rules for something else that people name.
   *
   * @param what the word for it in the message
   */
  public static @Nullable String problem(String what, String name) {
    var length = VisibleText.length(name);
    if (length == 0 || length > MAX_LENGTH) {
      return "The " + what + " must have 1 to 80 characters.";
    }
    if (name.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
      return "The " + what + " is too long. Use fewer accents or simpler emoji.";
    }
    return VisibleText.isOneLine(name) ? null : "The " + what + " must be a single line of text.";
  }
}
