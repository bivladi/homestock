package dev.homestock.inventory.domain.model;

import java.util.List;

/**
 * A part of the activity, newest first.
 *
 * @param more whether there are older changes
 */
public record ChangePage(List<ItemChange> changes, boolean more) {}
