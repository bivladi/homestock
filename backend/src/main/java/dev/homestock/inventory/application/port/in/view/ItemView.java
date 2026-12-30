package dev.homestock.inventory.application.port.in.view;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Something a household keeps.
 *
 * @param amount in whole things. Null when the item is not counted
 * @param low time to buy more
 * @param runningLow somebody marked the item as low, whatever its amount
 * @param placeIds in the same order every time
 */
public record ItemView(
    UUID id,
    String name,
    @Nullable String unit,
    @Nullable Integer amount,
    int minimum,
    boolean low,
    boolean runningLow,
    List<UUID> placeIds,
    long version) {}
