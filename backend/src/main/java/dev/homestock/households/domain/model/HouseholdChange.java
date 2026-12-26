package dev.homestock.households.domain.model;

import org.jspecify.annotations.Nullable;

/** The details a person asked to change. A missing value stays as it is. */
public record HouseholdChange(
    @Nullable String name, @Nullable String timezone, @Nullable String currency) {

  /** The details after this change, checked by the same rules as a new household. */
  public HouseholdDetails applyTo(Household household) {
    return new HouseholdDetails(
        name == null ? household.name() : name,
        timezone == null ? household.timezone() : timezone,
        currency == null ? household.currency() : currency);
  }
}
