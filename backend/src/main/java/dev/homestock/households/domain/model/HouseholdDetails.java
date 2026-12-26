package dev.homestock.households.domain.model;

import dev.homestock.households.domain.exception.InvalidHouseholdException;
import java.text.BreakIterator;
import java.time.ZoneId;
import java.util.Currency;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The details of a household that its admins may change, each checked against spec 2.2.
 *
 * @param name 1 to 80 characters as people see them, on one line, without spaces at either end
 * @param timezone a region timezone known to Java, such as Europe/Berlin
 * @param currency an ISO 4217 code in capitals, such as EUR
 */
public record HouseholdDetails(String name, String timezone, String currency) {
  public static final int MAX_NAME_LENGTH = 80;

  private static final Pattern CURRENCY_CODE = Pattern.compile("[A-Z]{3}");

  public HouseholdDetails {
    name = stripInvisible(name);
    var length = visibleLength(name);
    if (length == 0 || length > MAX_NAME_LENGTH) {
      throw new InvalidHouseholdException("name", "The name must have 1 to 80 characters.");
    }
    if (name.codePoints().anyMatch(c -> Character.getType(c) == Character.CONTROL)) {
      throw new InvalidHouseholdException("name", "The name must be a single line of text.");
    }
    if (!ZoneId.getAvailableZoneIds().contains(timezone)) {
      throw new InvalidHouseholdException("timezone", "This timezone is not known.");
    }
    if (!CURRENCY_CODE.matcher(currency).matches() || !isKnownCurrency(currency)) {
      throw new InvalidHouseholdException("currency", "This currency is not known.");
    }
  }

  /** Removes spaces at both ends, including non-breaking and zero-width ones. */
  private static String stripInvisible(String text) {
    var start = 0;
    var end = text.length();
    while (start < end && isInvisible(text.codePointAt(start))) {
      start += Character.charCount(text.codePointAt(start));
    }
    while (end > start && isInvisible(text.codePointBefore(end))) {
      end -= Character.charCount(text.codePointBefore(end));
    }
    return text.substring(start, end);
  }

  private static boolean isInvisible(int c) {
    return Character.isWhitespace(c)
        || Character.isSpaceChar(c)
        || Character.getType(c) == Character.FORMAT;
  }

  /** Characters as people see them: 👨‍👩‍👧 and ❤️ count as one each, though made of several. */
  private static int visibleLength(String text) {
    var characters = BreakIterator.getCharacterInstance(Locale.ROOT);
    characters.setText(text);
    var count = 0;
    while (characters.next() != BreakIterator.DONE) {
      count++;
    }
    return count;
  }

  private static boolean isKnownCurrency(String code) {
    return Currency.getAvailableCurrencies().stream()
        .anyMatch(c -> c.getCurrencyCode().equals(code));
  }
}
