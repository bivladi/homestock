package dev.homestock.households.application.port.in.view;

import dev.homestock.households.domain.enums.Role;
import java.time.Instant;
import java.util.UUID;

/**
 * An invitation for the person who has just sent it.
 *
 * @param email in lower case
 */
public record SentInvitationView(UUID id, String email, Role role, Instant expiresAt) {}
