package dev.homestock.households.application.service;

import dev.homestock.households.application.port.in.ManageInvitations;
import dev.homestock.households.application.port.in.command.SendInvitation;
import dev.homestock.households.application.port.in.view.InvitationPreviewView;
import dev.homestock.households.application.port.in.view.InvitationView;
import dev.homestock.households.application.port.in.view.SentInvitationView;
import dev.homestock.households.application.port.out.HouseholdStore;
import dev.homestock.households.application.port.out.InvitationMailer;
import dev.homestock.households.application.port.out.InvitationStore;
import dev.homestock.households.application.port.out.MembershipStore;
import dev.homestock.households.domain.enums.Action;
import dev.homestock.households.domain.enums.InvitationStatus;
import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.exception.AlreadyMemberException;
import dev.homestock.households.domain.exception.HouseholdNotFoundException;
import dev.homestock.households.domain.exception.InvitationNotEmailedException;
import dev.homestock.households.domain.exception.InvitationNotFoundException;
import dev.homestock.households.domain.exception.InvitationNotValidException;
import dev.homestock.households.domain.exception.NotAllowedException;
import dev.homestock.households.domain.exception.TooManyInvitationsException;
import dev.homestock.households.domain.model.EmailAddress;
import dev.homestock.households.domain.model.Invitation;
import dev.homestock.households.domain.model.InvitationCreated;
import dev.homestock.households.domain.model.InvitationToken;
import dev.homestock.households.domain.policy.Permissions;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Invitations to a household: spec 2.4. Every change locks the household row first, so two changes
 * at once see each other's result (spec 3.2).
 */
@Service
class InvitationService implements ManageInvitations {
  private static final Logger log = LoggerFactory.getLogger(InvitationService.class);

  private final HouseholdStore households;
  private final MembershipStore memberships;
  private final InvitationStore invitations;
  private final InvitationMailer mailer;
  private final ApplicationEventPublisher events;
  private final InvitationViews views;

  InvitationService(
      HouseholdStore households,
      MembershipStore memberships,
      InvitationStore invitations,
      InvitationMailer mailer,
      ApplicationEventPublisher events,
      InvitationViews views) {
    this.households = households;
    this.memberships = memberships;
    this.invitations = invitations;
    this.mailer = mailer;
    this.events = events;
    this.views = views;
  }

  @Override
  @Transactional(readOnly = true)
  public List<InvitationView> list(UUID userId, UUID householdId) {
    requireManager(userId, householdId);
    return views.views(invitations.usable(householdId, Instant.now()));
  }

  @Override
  @Transactional
  public SentInvitationView send(UUID userId, UUID householdId, SendInvitation sent) {
    var email = new EmailAddress(sent.email());
    var role = sent.role();
    var actor = lockAndRequireManager(userId, householdId);
    if (!Permissions.mayAssign(actor, role)) {
      throw NotAllowedException.toAssign(role);
    }
    if (memberships.hasMemberWithEmail(householdId, email)) {
      throw new AlreadyMemberException();
    }
    // As exact as the database keeps it, so the answer and a later list say the same.
    var now = Instant.now().truncatedTo(ChronoUnit.MICROS);
    invitations.findPending(householdId, email).ifPresent(old -> replace(old, actor, userId, now));
    if (invitations.countUsable(householdId, now) >= Invitation.MAX_PENDING) {
      throw new TooManyInvitationsException();
    }
    var invitation =
        invitations.add(householdId, email, role, userId, now.plus(Invitation.VALID_FOR));
    events.publishEvent(new InvitationCreated(invitation.id()));
    log.info(
        "Invitation {} to household {} as {} sent by user {}",
        invitation.id(),
        householdId,
        role,
        userId);
    return views.sent(invitation);
  }

  @Override
  @Transactional
  public void revoke(UUID userId, UUID householdId, UUID invitationId) {
    var actor = lockAndRequireManager(userId, householdId);
    var invitation =
        invitations
            .find(householdId, invitationId)
            .filter(found -> found.status() == InvitationStatus.PENDING)
            .orElseThrow(InvitationNotFoundException::new);
    if (!Permissions.mayAssign(actor, invitation.role())) {
      throw NotAllowedException.toRevokeInvitationAs(invitation.role());
    }
    invitations.revoke(invitationId);
    log.info("Invitation {} revoked by user {}", invitationId, userId);
  }

  @Override
  @Transactional(readOnly = true)
  public InvitationPreviewView preview(String token) {
    return invitations
        .details(parse(token).hash())
        .filter(details -> details.invitation().usable(Instant.now()))
        .map(views::preview)
        .orElseThrow(InvitationNotValidException::new);
  }

  @Override
  @Transactional
  public UUID accept(UUID userId, @Nullable String email, boolean emailVerified, String token) {
    var hash = parse(token).hash();
    var householdId = invitations.householdOf(hash).orElseThrow(InvitationNotValidException::new);
    households.lock(householdId);
    var invitation =
        invitations.details(hash).orElseThrow(InvitationNotValidException::new).invitation();
    invitation.checkAcceptableBy(email, emailVerified, Instant.now());
    // The invitation counts even if the inviter has lost the right to invite (spec 2.4).
    if (memberships.roleOf(householdId, userId).isEmpty()) {
      memberships.add(householdId, userId, invitation.role());
    }
    invitations.accept(invitation.id());
    log.info("Invitation {} accepted by user {}", invitation.id(), userId);
    return householdId;
  }

  @Override
  @Transactional
  public void deliver(UUID invitationId) {
    var details = invitations.details(invitationId).orElse(null);
    if (details == null || !details.invitation().usable(Instant.now())) {
      log.info("Invitation {} is no longer valid, so it is not emailed", invitationId);
      return;
    }
    var token = InvitationToken.create();
    try {
      mailer.send(details, token);
    } catch (InvitationNotEmailedException e) {
      // The exception keeps the event, so the email is tried again, with another token.
      log.warn("Invitation {} not emailed, will retry: {}", invitationId, e.getMessage());
      throw e;
    }
    // Only now: storing it locks the invitation, and revoking must not wait for the mail server.
    if (invitations.storeTokenHash(invitationId, token.hash())) {
      log.info("Invitation {} emailed", invitationId);
    } else {
      log.info("Invitation {} ended while it was emailed, so its link does not work", invitationId);
    }
  }

  /** Text that cannot be a token is answered like a token that nobody has. */
  private static InvitationToken parse(String token) {
    return InvitationToken.parse(token).orElseThrow(InvitationNotValidException::new);
  }

  /** Replacing revokes, so it needs the same right, unless the old one has expired anyway. */
  private void replace(Invitation old, Role actor, UUID userId, Instant now) {
    if (old.usable(now) && !Permissions.mayAssign(actor, old.role())) {
      throw NotAllowedException.toRevokeInvitationAs(old.role());
    }
    invitations.revoke(old.id());
    log.info("Invitation {} replaced by user {}", old.id(), userId);
  }

  private Role lockAndRequireManager(UUID userId, UUID householdId) {
    if (!households.lock(householdId)) {
      throw new HouseholdNotFoundException();
    }
    return requireManager(userId, householdId);
  }

  /** The caller's role, or 404 for a non-member and 403 for one who may not manage invitations. */
  private Role requireManager(UUID userId, UUID householdId) {
    var role = memberships.roleOf(householdId, userId).orElseThrow(HouseholdNotFoundException::new);
    if (!Permissions.allows(role, Action.MANAGE_INVITATIONS)) {
      throw new NotAllowedException(Action.MANAGE_INVITATIONS);
    }
    return role;
  }
}
