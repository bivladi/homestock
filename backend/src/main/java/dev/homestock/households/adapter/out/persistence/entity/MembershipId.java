package dev.homestock.households.adapter.out.persistence.entity;

import jakarta.persistence.Embeddable;
import java.util.UUID;

@Embeddable
public record MembershipId(UUID householdId, UUID userId) {}
