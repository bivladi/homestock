package dev.homestock.households.domain.exception;

/**
 * The household does not exist, or the caller is not a member. The two look the same, so that
 * nobody learns which households exist.
 */
public final class HouseholdNotFoundException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public HouseholdNotFoundException() {
    super("This household does not exist, or you are not a member of it.");
  }
}
