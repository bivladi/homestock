package dev.homestock.inventory.domain.model;

import dev.homestock.inventory.domain.exception.InvalidEntryException;
import dev.homestock.inventory.domain.policy.Names;
import dev.homestock.text.VisibleText;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What a person adds to the "to buy" list: an item, or a text, which follows the rules of names.
 */
public record NewEntry(@Nullable UUID itemId, @Nullable String text) {
  public NewEntry {
    if ((itemId == null) == (text == null)) {
      throw new InvalidEntryException("text", "Send either an item or a text.");
    }
    if (text != null) {
      text = VisibleText.tidy(text);
      var problem = Names.problem("text", text);
      if (problem != null) {
        throw new InvalidEntryException("text", problem);
      }
    }
  }
}
