package dev.homestock.inventory.application.port.in.command;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * An item that a person adds.
 *
 * @param unit the word after the amount, such as "rolls"
 * @param amount null when the item is not counted
 * @param minimum the item is low when there is less of it. Null for the usual one
 * @param placeIds null for none
 */
public record AddItem(
    String name,
    @Nullable String unit,
    @Nullable Integer amount,
    @Nullable Integer minimum,
    @Nullable List<UUID> placeIds) {}
