package dev.homestock.households.application.port.in.view;

import dev.homestock.households.domain.enums.Role;

/**
 * What the link of an invitation leads to.
 *
 * @param invitedBy the display name of the person who sent it
 * @param email the only address that can accept it
 */
public record InvitationPreviewView(
    String householdName, Role role, String invitedBy, String email) {}
