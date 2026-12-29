package dev.homestock.inventory.adapter.out.persistence.entity;

import dev.homestock.inventory.domain.enums.ChangeKind;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Generated;
import org.jspecify.annotations.Nullable;

// Hibernate and queries read the fields, not Java code.
@SuppressWarnings("UnusedVariable")
@Entity
@Table(name = "item_change")
public class ItemChangeEntity {
  /** From the database, with uuidv7(). Null until saved. */
  @Id @Generated private @Nullable UUID id;

  private UUID householdId;
  private UUID itemId;

  @Enumerated(EnumType.STRING)
  private ChangeKind kind;

  private UUID userId;
  private @Nullable Integer amountDifference;
  private @Nullable Integer amountAfter;
  private @Nullable UUID idempotencyKey;

  protected ItemChangeEntity() {}

  public ItemChangeEntity(UUID householdId, UUID itemId, ChangeKind kind, UUID userId) {
    this.householdId = householdId;
    this.itemId = itemId;
    this.kind = kind;
    this.userId = userId;
  }

  public ItemChangeEntity withAmount(@Nullable Integer difference, @Nullable Integer after) {
    amountDifference = difference;
    amountAfter = after;
    return this;
  }

  public ItemChangeEntity withKey(UUID key) {
    idempotencyKey = key;
    return this;
  }

  public UUID itemId() {
    return itemId;
  }
}
