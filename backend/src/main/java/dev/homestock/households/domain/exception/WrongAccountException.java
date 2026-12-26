package dev.homestock.households.domain.exception;

/** The caller's account does not have the invited email address, or has not verified it. */
public final class WrongAccountException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public WrongAccountException() {
    super("This invitation is for another email address. Sign in with the invited address.");
  }
}
