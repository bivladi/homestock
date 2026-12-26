package dev.homestock.households.adapter.in.event;

import dev.homestock.households.application.port.in.ManageInvitations;
import dev.homestock.households.domain.model.InvitationCreated;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Has each new invitation emailed after it is saved. Spring Modulith keeps the event in the
 * database until that has worked, and the retry job publishes the failed ones again.
 */
@Component
class InvitationMailing {
  /**
   * How many retries may wait or run. Modulith always takes the oldest failed ones, so addresses
   * that are refused every time hold up all others once there are this many. It must also stay low
   * enough for {@link MailConfiguration} to work through them, with a server that hangs, before
   * they count as interrupted (application.yaml).
   */
  private static final int MAX_RETRIES = 50;

  private final ManageInvitations invitations;
  private final FailedEventPublications failed;
  private final Duration retryEvery;

  InvitationMailing(
      ManageInvitations invitations,
      FailedEventPublications failed,
      @Value("${homestock.invitations.retry-every}") Duration retryEvery) {
    this.invitations = invitations;
    this.failed = failed;
    this.retryEvery = retryEvery;
  }

  // Not @ApplicationModuleListener: transactions start in the service.
  @Async(MailConfiguration.MAIL_THREADS)
  @TransactionalEventListener
  void email(InvitationCreated event) {
    invitations.deliver(event.invitationId());
  }

  /** Only deliveries marked as failed, so one that is still running is not sent twice. */
  @Scheduled(fixedDelayString = "${homestock.invitations.retry-every}")
  void retry() {
    failed.resubmit(
        ResubmissionOptions.defaults().withMinAge(retryEvery).withMaxInFlight(MAX_RETRIES));
  }
}
