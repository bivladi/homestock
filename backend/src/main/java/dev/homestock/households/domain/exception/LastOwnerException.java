package dev.homestock.households.domain.exception;

/** The change would leave the household without an OWNER. */
public final class LastOwnerException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public LastOwnerException() {
    super("A household needs an owner. Make someone else an owner first.");
  }
}
