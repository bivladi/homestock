package dev.homestock.inventory.domain.model;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * An entry with the names of the people behind it, who may have left the household.
 *
 * @param addedBy null when the app added it
 * @param finishedBy the change that it was bought or arrived with. Null while it is open, for a
 *     text, and when that change was undone
 */
public record NamedEntry(
    Entry entry, @Nullable String addedBy, @Nullable String orderedBy, @Nullable UUID finishedBy) {}
