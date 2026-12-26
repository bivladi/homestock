package dev.homestock.households.application.port.out;

import dev.homestock.households.domain.model.InvitationDetails;
import dev.homestock.households.domain.model.InvitationToken;

/** Sends the email with the link to an invitation. */
public interface InvitationMailer {
  /**
   * Returns when the mail server has taken the email, and throws {@link
   * dev.homestock.households.domain.exception.InvitationNotEmailedException} when it has not.
   */
  void send(InvitationDetails invitation, InvitationToken token);
}
