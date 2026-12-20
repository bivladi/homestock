package dev.homestock.households.domain;

import java.time.Instant;
import java.util.UUID;

/** A person in a household, by display name: members do not see each other's addresses. */
public record Member(UUID userId, String name, Role role, Instant joinedAt) {}
