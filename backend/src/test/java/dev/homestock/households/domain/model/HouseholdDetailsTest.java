package dev.homestock.households.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.households.domain.exception.InvalidHouseholdException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HouseholdDetailsTest {
  @Test
  void stripsTheName() {
    assertThat(new HouseholdDetails("  Home ", "UTC", "EUR").name()).isEqualTo("Home");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   ", "\t\n"})
  void refusesABlankName(String name) {
    assertRefused(() -> new HouseholdDetails(name, "UTC", "EUR"), "name");
  }

  @ParameterizedTest
  @ValueSource(strings = {"\u00A0\u00A0", "\u200B", " \u2007\u202F ", "\u3000"})
  void refusesANameWithoutVisibleCharacters(String name) {
    assertRefused(() -> new HouseholdDetails(name, "UTC", "EUR"), "name");
  }

  @Test
  void stripsInvisibleSpacesAtBothEnds() {
    assertThat(new HouseholdDetails("\u00A0Home\u200B ", "UTC", "EUR").name()).isEqualTo("Home");
  }

  @ParameterizedTest
  @ValueSource(strings = {"Home\u0000", "Home\nAway", "Home\tAway"})
  void refusesControlCharacters(String name) {
    assertRefused(() -> new HouseholdDetails(name, "UTC", "EUR"), "name");
  }

  @Test
  void countsEmojiMadeOfSeveralCodePointsAsOne() {
    for (var emoji : new String[] {"❤️", "👍🏽", "👨‍👩‍👧", "🇩🇪"}) {
      assertThat(new HouseholdDetails(emoji.repeat(80), "UTC", "EUR").name())
          .isEqualTo(emoji.repeat(80));
      assertRefused(() -> new HouseholdDetails(emoji.repeat(81), "UTC", "EUR"), "name");
    }
  }

  @Test
  void countsCharactersAsPeopleDo() {
    var eightyHouses = "🏠".repeat(80);
    assertThat(new HouseholdDetails(eightyHouses, "UTC", "EUR").name()).isEqualTo(eightyHouses);

    assertThat(new HouseholdDetails("a".repeat(80), "UTC", "EUR").name()).hasSize(80);
    assertRefused(() -> new HouseholdDetails("a".repeat(81), "UTC", "EUR"), "name");
  }

  @ParameterizedTest
  @ValueSource(strings = {"Mars/Base", "+03:00", "", "europe/berlin"})
  void refusesAnUnknownTimezone(String timezone) {
    assertRefused(() -> new HouseholdDetails("Home", timezone, "EUR"), "timezone");
  }

  @ParameterizedTest
  @ValueSource(strings = {"Europe/Berlin", "UTC", "America/Argentina/Buenos_Aires"})
  void acceptsARegionTimezone(String timezone) {
    assertThat(new HouseholdDetails("Home", timezone, "EUR").timezone()).isEqualTo(timezone);
  }

  @ParameterizedTest
  @ValueSource(strings = {"eur", "EURO", "XYZ", ""})
  void refusesAnUnknownCurrency(String currency) {
    assertRefused(() -> new HouseholdDetails("Home", "UTC", currency), "currency");
  }

  @Test
  void acceptsEur() {
    assertThat(new HouseholdDetails("Home", "UTC", "EUR").currency()).isEqualTo("EUR");
  }

  private static void assertRefused(Runnable create, String field) {
    assertThatThrownBy(create::run)
        .isInstanceOfSatisfying(
            InvalidHouseholdException.class, e -> assertThat(e.field()).isEqualTo(field));
  }
}
