package dev.homestock.households.adapter.in.web;

import dev.homestock.contract.InvitationPreview;
import dev.homestock.contract.NewInvitation;
import dev.homestock.contract.PendingInvitation;
import dev.homestock.households.application.port.in.command.SendInvitation;
import dev.homestock.households.application.port.in.view.InvitationPreviewView;
import dev.homestock.households.application.port.in.view.InvitationView;
import dev.homestock.households.application.port.in.view.SentInvitationView;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

/** Between the contract and the input port. */
@Mapper(uses = UtcTimes.class, unmappedSourcePolicy = ReportingPolicy.ERROR)
interface InvitationsWebMapper {
  SendInvitation send(NewInvitation invitation);

  List<PendingInvitation> pending(List<InvitationView> invitations);

  /**
   * An invitation that was just sent, for the person who sent it.
   *
   * @param invitedBy their display name
   */
  PendingInvitation sent(SentInvitationView invitation, String invitedBy);

  InvitationPreview preview(InvitationPreviewView preview);
}
