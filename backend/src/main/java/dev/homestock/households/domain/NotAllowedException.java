package dev.homestock.households.domain;

/** The caller is a member, but their role does not allow the action. */
public final class NotAllowedException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public NotAllowedException(Action action) {
    super("Your role does not allow " + action.description() + ".");
  }
}
