package dev.homestock.inventory.domain.model;

import java.util.UUID;

/**
 * A label for items that says where to look, such as "Bathroom".
 *
 * @param itemCount how many items have it, without removed ones
 */
public record Place(UUID id, String name, long itemCount, long version) {}
