package dev.homestock.inventory.domain.model;

import org.jspecify.annotations.Nullable;

/**
 * What one change does to an item. Null means that it does not touch it.
 *
 * @param difference added to the amount. An item that is not counted has 0 for this
 * @param counting true when counting starts, false when it stops
 * @param runningLow true when the item gets the mark, false when it loses it
 */
public record Effect(
    @Nullable Integer difference, @Nullable Boolean counting, @Nullable Boolean runningLow) {}
