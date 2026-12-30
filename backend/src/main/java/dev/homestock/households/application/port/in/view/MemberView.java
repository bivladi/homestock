package dev.homestock.households.application.port.in.view;

import dev.homestock.households.domain.enums.Role;
import java.time.Instant;
import java.util.UUID;

/** A person in a household, by display name: members do not see the addresses of others. */
public record MemberView(UUID userId, String name, Role role, Instant joinedAt) {}
