package dev.homestock.inventory.application.port.in.command;

import dev.homestock.inventory.domain.enums.EntryStatus;
import org.jspecify.annotations.Nullable;

/**
 * What happens to an entry of the "to buy" list.
 *
 * @param version the one this is based on
 * @param quantity needed for a counted item that is ordered or comes home
 */
public record ChangeEntry(long version, EntryStatus status, @Nullable Integer quantity) {}
