package dev.homestock.households.domain.exception;

/** The invited address belongs to a member of the household. */
public final class AlreadyMemberException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public AlreadyMemberException() {
    super("This person is already a member.");
  }
}
