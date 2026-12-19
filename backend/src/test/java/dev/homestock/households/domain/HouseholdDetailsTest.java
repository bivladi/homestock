package dev.homestock.households.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
