package dev.homestock.households.application.port.in.view;

import dev.homestock.households.domain.enums.Role;
import java.util.UUID;

/** A household as one of its members sees it, with the role of that member. */
public record HouseholdView(
    UUID id, String name, String timezone, String currency, long version, Role role) {}
