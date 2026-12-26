package dev.homestock.households.adapter.in.web;

import dev.homestock.contract.AcceptedInvitation;
import dev.homestock.contract.InvitationPreview;
import dev.homestock.contract.InvitationsApi;
import dev.homestock.contract.NewInvitation;
import dev.homestock.contract.PendingInvitation;
import dev.homestock.contract.TokenBody;
import dev.homestock.households.application.port.in.ManageInvitations;
import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.exception.InvitationNotValidException;
import dev.homestock.households.domain.model.EmailAddress;
import dev.homestock.households.domain.model.InvitationToken;
import dev.homestock.identity.application.port.in.CurrentUser;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Translates between the contract and the invitation use cases. No rules live here. */
@RestController
class InvitationsController implements InvitationsApi {
  private final ManageInvitations invitations;
  private final CurrentUser currentUser;

  InvitationsController(ManageInvitations invitations, CurrentUser currentUser) {
    this.invitations = invitations;
    this.currentUser = currentUser;
  }

  @Override
  public ResponseEntity<List<PendingInvitation>> listInvitations(UUID householdId) {
    var list =
        invitations.list(currentUser.id(), householdId).stream()
            .map(i -> pending(i.id(), i.email(), i.role(), i.invitedBy(), i.expiresAt()))
            .toList();
    return ResponseEntity.ok(list);
  }

  @Override
  public ResponseEntity<PendingInvitation> sendInvitation(UUID householdId, NewInvitation body) {
    var caller = currentUser.get();
    var role = Role.valueOf(body.role().name());
    var sent = invitations.send(caller.id(), householdId, new EmailAddress(body.email()), role);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(
            pending(sent.id(), sent.email().value(), sent.role(), caller.name(), sent.expiresAt()));
  }

  @Override
  public ResponseEntity<Void> revokeInvitation(UUID householdId, UUID invitationId) {
    invitations.revoke(currentUser.id(), householdId, invitationId);
    return ResponseEntity.noContent().build();
  }

  @Override
  public ResponseEntity<InvitationPreview> previewInvitation(TokenBody body) {
    var details = invitations.preview(token(body));
    return ResponseEntity.ok(
        new InvitationPreview(
            details.householdName(),
            HouseholdsController.role(details.invitation().role()),
            details.inviterName(),
            details.invitation().email().value()));
  }

  @Override
  public ResponseEntity<AcceptedInvitation> acceptInvitation(TokenBody body) {
    var caller = currentUser.get();
    var householdId =
        invitations.accept(caller.id(), caller.email(), caller.emailVerified(), token(body));
    return ResponseEntity.ok(new AcceptedInvitation(householdId));
  }

  /** Text that cannot be a token is answered like a token that nobody has. */
  private static InvitationToken token(TokenBody body) {
    return InvitationToken.parse(body.token()).orElseThrow(InvitationNotValidException::new);
  }

  private static PendingInvitation pending(
      UUID id, String email, Role role, String invitedBy, Instant expiresAt) {
    return new PendingInvitation(
        id, email, HouseholdsController.role(role), invitedBy, expiresAt.atOffset(ZoneOffset.UTC));
  }
}
