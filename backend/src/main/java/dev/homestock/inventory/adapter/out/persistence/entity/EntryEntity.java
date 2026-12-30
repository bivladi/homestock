package dev.homestock.inventory.adapter.out.persistence.entity;

import dev.homestock.inventory.domain.enums.EntryStatus;
import dev.homestock.inventory.domain.model.Entry;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Generated;
import org.jspecify.annotations.Nullable;

// Hibernate and queries read the fields, not Java code.
@SuppressWarnings("UnusedVariable")
@Entity
@Table(name = "shopping_list_entry")
public class EntryEntity {
  /** From the database, with uuidv7(). Null until saved. */
  @Id @Generated private @Nullable UUID id;

  private UUID householdId;
  private @Nullable UUID itemId;
  private @Nullable String text;

  @Enumerated(EnumType.STRING)
  private EntryStatus status = EntryStatus.TO_BUY;

  private @Nullable Integer quantity;
  private @Nullable UUID addedBy;
  private @Nullable UUID orderedBy;
  private @Nullable Instant orderedAt;
  private @Nullable UUID idempotencyKey;

  /** Hibernate counts it up with every change. */
  @Version private long version;

  protected EntryEntity() {}

  public EntryEntity(UUID householdId, @Nullable UUID itemId, @Nullable String text) {
    this.householdId = householdId;
    this.itemId = itemId;
    this.text = text;
  }

  public EntryEntity addedBy(UUID userId, UUID key) {
    addedBy = userId;
    idempotencyKey = key;
    return this;
  }

  /** The item or text of an entry never changes. */
  public void change(Entry entry) {
    status = entry.status();
    quantity = entry.quantity();
    addedBy = entry.addedBy();
    orderedBy = entry.orderedBy();
    orderedAt = entry.orderedAt();
  }

  public Entry entry() {
    return new Entry(
        Objects.requireNonNull(id, "not saved yet"),
        itemId,
        text,
        status,
        quantity,
        addedBy,
        orderedBy,
        orderedAt,
        version);
  }
}
