package dev.homestock.inventory.adapter.out.persistence.entity;

import dev.homestock.inventory.domain.model.NamedEntry;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** What a query for an entry with its names returns. */
public record EntryRow(
    EntryEntity entry,
    @Nullable String addedBy,
    @Nullable String orderedBy,
    @Nullable UUID finishedBy) {
  public NamedEntry toDomain() {
    return new NamedEntry(entry.entry(), addedBy, orderedBy, finishedBy);
  }
}
