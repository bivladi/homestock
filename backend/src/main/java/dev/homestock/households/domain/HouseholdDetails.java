package dev.homestock.households.domain;

import java.time.ZoneId;
import java.util.Currency;
import java.util.regex.Pattern;

/**
 * The details of a household that its admins may change, each checked against spec 2.2.
 *
 * @param name 1 to 80 characters as people count them, without spaces at either end
 * @param timezone a region timezone known to Java, such as Europe/Berlin
 * @param currency an ISO 4217 code in capitals, such as EUR
 */
public record HouseholdDetails(String name, String timezone, String currency) {
  public static final int MAX_NAME_LENGTH = 80;

  private static final Pattern CURRENCY_CODE = Pattern.compile("[A-Z]{3}");

  public HouseholdDetails {
    name = name.strip();
    // Code points, so that an emoji counts as one character, as people count it.
    var length = name.codePointCount(0, name.length());
    if (length == 0 || length > MAX_NAME_LENGTH) {
      throw new InvalidHouseholdException("name", "The name must have 1 to 80 characters.");
    }
    if (!ZoneId.getAvailableZoneIds().contains(timezone)) {
      throw new InvalidHouseholdException("timezone", "This timezone is not known.");
    }
    if (!CURRENCY_CODE.matcher(currency).matches() || !isKnownCurrency(currency)) {
      throw new InvalidHouseholdException("currency", "This currency is not known.");
    }
  }

  private static boolean isKnownCurrency(String code) {
    return Currency.getAvailableCurrencies().stream()
        .anyMatch(c -> c.getCurrencyCode().equals(code));
  }
}
