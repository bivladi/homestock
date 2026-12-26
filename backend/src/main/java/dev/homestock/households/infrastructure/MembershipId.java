package dev.homestock.households.infrastructure;

import jakarta.persistence.Embeddable;
import java.util.UUID;

@Embeddable
record MembershipId(UUID householdId, UUID userId) {}
