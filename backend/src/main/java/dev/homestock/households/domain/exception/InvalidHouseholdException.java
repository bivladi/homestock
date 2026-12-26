package dev.homestock.households.domain.exception;

/** A household detail that breaks a rule. The field is named in the answer to the caller. */
public final class InvalidHouseholdException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  private final String field;

  public InvalidHouseholdException(String field, String message) {
    super(message);
    this.field = field;
  }

  public String field() {
    return field;
  }
}
