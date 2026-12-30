package dev.homestock.inventory.adapter.out.persistence.entity;

import dev.homestock.inventory.domain.model.ItemChange;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** What a query for a change with its names returns. */
public record ItemChangeRow(
    ItemChangeEntity change,
    String itemName,
    @Nullable Instant itemRemovedAt,
    String userName,
    @Nullable UUID undoneBy) {
  public ItemChange toDomain() {
    return change.toDomain(itemName, itemRemovedAt != null, userName, undoneBy != null);
  }
}
