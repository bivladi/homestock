package dev.homestock.households.application.port.in;

import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.model.EmailAddress;
import dev.homestock.households.domain.model.Invitation;
import dev.homestock.households.domain.model.InvitationDetails;
import dev.homestock.households.domain.model.InvitationToken;
import dev.homestock.households.domain.model.PendingInvitation;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Inviting people to a household. For people, the first argument is the person who asks. */
public interface ManageInvitations {
  /** The invitations that can still be accepted, newest first. */
  List<PendingInvitation> list(UUID userId, UUID householdId);

  /** Invites someone. A pending invitation to the same address is revoked. */
  Invitation send(UUID userId, UUID householdId, EmailAddress email, Role role);

  void revoke(UUID userId, UUID householdId, UUID invitationId);

  /** What the link with this token leads to. For anyone who has the link. */
  InvitationDetails preview(InvitationToken token);

  /**
   * Makes the person a member, unless they are one already.
   *
   * @param email the address of the person's account, if it has one
   * @return the household's id
   */
  UUID accept(UUID userId, @Nullable String email, boolean emailVerified, InvitationToken token);

  /**
   * Emails the link of an invitation, with a new token each time, unless the invitation can no
   * longer be accepted. Fails when the email was not sent. For the app itself, not for people.
   */
  void deliver(UUID invitationId);
}
