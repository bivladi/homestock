package dev.homestock.households.domain.exception;

/** The mail server did not take the email. It is tried again later. */
public final class InvitationNotEmailedException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  /**
   * @param reason goes into logs, so it holds no address and no text of the email. That is also why
   *     there is no cause: the mail server's own message can repeat both.
   */
  public InvitationNotEmailedException(String reason) {
    // No stack trace: a mail server that is down is no error in the code, and every retry fails.
    super(reason, null, false, false);
  }
}
