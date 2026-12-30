package dev.homestock.households.application.service;

import dev.homestock.households.application.port.in.view.InvitationPreviewView;
import dev.homestock.households.application.port.in.view.InvitationView;
import dev.homestock.households.application.port.in.view.SentInvitationView;
import dev.homestock.households.domain.model.Invitation;
import dev.homestock.households.domain.model.InvitationDetails;
import dev.homestock.households.domain.model.PendingInvitation;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Invitations as the input port shows them. */
@Mapper
interface InvitationViews {
  List<InvitationView> views(List<PendingInvitation> invitations);

  @Mapping(target = "email", source = "email.value")
  SentInvitationView sent(Invitation invitation);

  @Mapping(target = "role", source = "invitation.role")
  @Mapping(target = "invitedBy", source = "inviterName")
  @Mapping(target = "email", source = "invitation.email.value")
  InvitationPreviewView preview(InvitationDetails details);
}
