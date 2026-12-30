package dev.homestock.households.application.port.in.view;

import dev.homestock.households.domain.enums.Role;
import java.time.Instant;
import java.util.UUID;

/**
 * An invitation as the page of the household shows it.
 *
 * @param invitedBy the display name of the person who sent it
 */
public record InvitationView(
    UUID id, String email, Role role, String invitedBy, Instant expiresAt) {}
