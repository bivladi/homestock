package dev.homestock.households.domain.model;

/** An invitation with the names that its email and its page show. */
public record InvitationDetails(Invitation invitation, String householdName, String inviterName) {}
