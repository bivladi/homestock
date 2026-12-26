package dev.homestock.households.adapter.out.mail;

import dev.homestock.households.application.port.out.InvitationMailer;
import dev.homestock.households.domain.exception.InvitationNotEmailedException;
import dev.homestock.households.domain.model.InvitationDetails;
import dev.homestock.households.domain.model.InvitationToken;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;

@Component
class SmtpInvitationMailer implements InvitationMailer {
  private static final DateTimeFormatter DAY =
      DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH).withZone(ZoneOffset.UTC);

  private final MailSender mail;
  private final String from;
  private final String publicUrl;

  SmtpInvitationMailer(
      MailSender mail,
      @Value("${homestock.mail-from}") String from,
      @Value("${homestock.public-url}") String publicUrl) {
    this.mail = mail;
    this.from = from;
    this.publicUrl = publicUrl;
  }

  @Override
  public void send(InvitationDetails details, InvitationToken token) {
    var invitation = details.invitation();
    var inviter = onOneLine(details.inviterName());
    var household = onOneLine(details.householdName());
    var message = new SimpleMailMessage();
    message.setFrom(from);
    message.setTo(invitation.email().value());
    message.setSubject("%s invited you to %s on Homestock".formatted(inviter, household));
    // The token comes after #, which browsers do not send to servers (spec 3.6).
    message.setText(
        """
        %s invited you to join "%s" on Homestock as %s.

        To accept, open this link:

        %s/invitation#token=%s

        It works once, until %s. If you did not expect this email, you can ignore it.
        """
            .formatted(
                inviter,
                household,
                invitation.role(),
                publicUrl,
                token.value(),
                DAY.format(invitation.expiresAt())));
    try {
      mail.send(message);
    } catch (MailException e) {
      throw new InvitationNotEmailedException(
          NestedExceptionUtils.getMostSpecificCause(e).getClass().getSimpleName());
    }
  }

  /** People choose these names. A line break in one could add a header or lines to the email. */
  private static String onOneLine(String name) {
    return name.replaceAll("[\\p{Cntrl}\\u2028\\u2029]+", " ");
  }
}
