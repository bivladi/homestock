package dev.homestock.households.adapter.out.persistence.entity;

import dev.homestock.households.domain.model.InvitationDetails;

/** What a query for an invitation with its names returns. */
public record InvitationRow(InvitationEntity invitation, String householdName, String inviterName) {
  public InvitationDetails toDomain() {
    return new InvitationDetails(invitation.toDomain(), householdName, inviterName);
  }
}
