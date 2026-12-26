package dev.homestock.households.domain.exception;

/** The household has as many pending invitations as it may have. */
public final class TooManyInvitationsException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public TooManyInvitationsException() {
    super("This household has 20 pending invitations. Revoke one first.");
  }
}
