package dev.homestock.households.domain.model;

import dev.homestock.households.domain.enums.Role;
import java.time.Instant;
import java.util.UUID;

/**
 * An invitation as the household's page shows it.
 *
 * @param invitedBy the display name of the person who sent it
 */
public record PendingInvitation(
    UUID id, String email, Role role, String invitedBy, Instant expiresAt) {}
