package dev.homestock.households.domain;

import java.util.UUID;

/** A household as one of its members sees it, with that member's role. */
public record Household(
    UUID id, String name, String timezone, String currency, long version, Role role) {}
