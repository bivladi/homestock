package dev.homestock.households.adapter.in.web;

import dev.homestock.contract.AcceptedInvitation;
import dev.homestock.contract.InvitationPreview;
import dev.homestock.contract.InvitationsApi;
import dev.homestock.contract.NewInvitation;
import dev.homestock.contract.PendingInvitation;
import dev.homestock.contract.TokenBody;
import dev.homestock.households.application.port.in.ManageInvitations;
import dev.homestock.identity.application.port.in.CurrentUser;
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
  private final InvitationsWebMapper mapper;

  InvitationsController(
      ManageInvitations invitations, CurrentUser currentUser, InvitationsWebMapper mapper) {
    this.invitations = invitations;
    this.currentUser = currentUser;
    this.mapper = mapper;
  }

  @Override
  public ResponseEntity<List<PendingInvitation>> listInvitations(UUID householdId) {
    return ResponseEntity.ok(mapper.pending(invitations.list(currentUser.id(), householdId)));
  }

  @Override
  public ResponseEntity<PendingInvitation> sendInvitation(UUID householdId, NewInvitation body) {
    var caller = currentUser.get();
    var sent = invitations.send(caller.id(), householdId, mapper.send(body));
    return ResponseEntity.status(HttpStatus.CREATED).body(mapper.sent(sent, caller.name()));
  }

  @Override
  public ResponseEntity<Void> revokeInvitation(UUID householdId, UUID invitationId) {
    invitations.revoke(currentUser.id(), householdId, invitationId);
    return ResponseEntity.noContent().build();
  }

  @Override
  public ResponseEntity<InvitationPreview> previewInvitation(TokenBody body) {
    return ResponseEntity.ok(mapper.preview(invitations.preview(body.token())));
  }

  @Override
  public ResponseEntity<AcceptedInvitation> acceptInvitation(TokenBody body) {
    var caller = currentUser.get();
    var householdId =
        invitations.accept(caller.id(), caller.email(), caller.emailVerified(), body.token());
    return ResponseEntity.ok(new AcceptedInvitation(householdId));
  }
}
