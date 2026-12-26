package dev.homestock.households.domain.exception;

/** The household has no member with this id. */
public final class MemberNotFoundException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public MemberNotFoundException() {
    super("This person is not a member of the household.");
  }
}
