package dev.homestock.inventory.domain.model;

import java.util.UUID;

/** A label for items that says where to look, such as "Bathroom". */
public record Place(UUID id, String name, long version) {}
