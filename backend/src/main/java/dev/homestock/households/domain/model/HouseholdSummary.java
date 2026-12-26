package dev.homestock.households.domain.model;

import dev.homestock.households.domain.enums.Role;
import java.util.UUID;

/** One line in a person's list of households. */
public record HouseholdSummary(UUID id, String name, Role role) {}
