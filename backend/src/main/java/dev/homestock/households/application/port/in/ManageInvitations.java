package dev.homestock.households.application.port.in;

import dev.homestock.households.application.port.in.command.SendInvitation;
import dev.homestock.households.application.port.in.view.InvitationPreviewView;
import dev.homestock.households.application.port.in.view.InvitationView;
import dev.homestock.households.application.port.in.view.SentInvitationView;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Inviting people to a household. For people, the first argument is the person who asks. */
public interface ManageInvitations {
  /** The invitations that can still be accepted, newest first. */
  List<InvitationView> list(UUID userId, UUID householdId);

  /** Invites someone. A pending invitation to the same address is revoked. */
  SentInvitationView send(UUID userId, UUID householdId, SendInvitation invitation);

  void revoke(UUID userId, UUID householdId, UUID invitationId);

  /** What the link with this token leads to. For anyone who has the link. */
  InvitationPreviewView preview(String token);

  /**
   * Makes the person a member, unless they are one already.
   *
   * @param email the address of the person's account, if it has one
   * @param token from the link. Any other text is answered like a token that nobody has
   * @return the household's id
   */
  UUID accept(UUID userId, @Nullable String email, boolean emailVerified, String token);

  /**
   * Emails the link of an invitation, with a new token each time, unless the invitation can no
   * longer be accepted. Fails when the email was not sent. For the app itself, not for people.
   */
  void deliver(UUID invitationId);
}
