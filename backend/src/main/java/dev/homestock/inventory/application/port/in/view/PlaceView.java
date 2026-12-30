package dev.homestock.inventory.application.port.in.view;

import java.util.UUID;

/**
 * A label for items that says where to look.
 *
 * @param itemCount how many items have it
 */
public record PlaceView(UUID id, String name, long itemCount, long version) {}
