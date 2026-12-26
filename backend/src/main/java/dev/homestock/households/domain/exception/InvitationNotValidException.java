package dev.homestock.households.domain.exception;

/** The link is expired, revoked, used or unknown. All look the same to the caller. */
public final class InvitationNotValidException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public InvitationNotValidException() {
    super("This invitation is no longer valid");
  }
}
