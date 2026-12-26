package dev.homestock.households.domain.exception;

/** The household has no such pending invitation. */
public final class InvitationNotFoundException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public InvitationNotFoundException() {
    super("No such invitation");
  }
}
