package dev.homestock.households.domain.exception;

/** A detail of a new invitation that breaks a rule. The field is named in the answer. */
public final class InvalidInvitationException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  private final String field;

  public InvalidInvitationException(String field, String message) {
    super(message);
    this.field = field;
  }

  public String field() {
    return field;
  }
}
