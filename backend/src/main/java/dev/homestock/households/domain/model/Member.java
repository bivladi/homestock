package dev.homestock.households.domain.model;

import dev.homestock.households.domain.enums.Role;
import java.time.Instant;
import java.util.UUID;

/** A person in a household, by display name: members do not see each other's addresses. */
public record Member(UUID userId, String name, Role role, Instant joinedAt) {}
