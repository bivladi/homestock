package dev.homestock.households.domain;

/** The caller is a member, but their role does not allow the action. */
public final class NotAllowedException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public NotAllowedException(Action action) {
    super("Your role in this household does not allow " + action + ".");
  }
}
