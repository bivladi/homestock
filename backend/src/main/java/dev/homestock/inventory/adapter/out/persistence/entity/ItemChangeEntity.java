package dev.homestock.inventory.adapter.out.persistence.entity;

import dev.homestock.inventory.domain.enums.ChangeKind;
import dev.homestock.inventory.domain.model.Effect;
import dev.homestock.inventory.domain.model.ItemChange;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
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

  /** From the database, with now(). Null until saved. */
  @Generated private @Nullable Instant at;

  private @Nullable Integer amountDifference;
  private @Nullable Integer amountAfter;
  private @Nullable Boolean counting;
  private @Nullable Boolean runningLow;
  private @Nullable UUID idempotencyKey;
  private @Nullable UUID undoes;
  private @Nullable UUID entryId;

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

  public ItemChangeEntity withEffect(Effect effect, @Nullable Integer after) {
    counting = effect.counting();
    runningLow = effect.runningLow();
    return withAmount(effect.difference(), after);
  }

  public ItemChangeEntity withKey(UUID key) {
    idempotencyKey = key;
    return this;
  }

  public ItemChangeEntity undoing(@Nullable UUID change) {
    undoes = change;
    return this;
  }

  public ItemChangeEntity finishing(UUID entry) {
    entryId = entry;
    return this;
  }

  public UUID id() {
    return Objects.requireNonNull(id, "not saved yet");
  }

  public UUID itemId() {
    return itemId;
  }

  public ItemChange toDomain(
      String itemName, boolean itemRemoved, String userName, boolean undone) {
    return new ItemChange(
        id(),
        kind,
        itemId,
        itemName,
        itemRemoved,
        userName,
        Objects.requireNonNull(at, "not saved yet"),
        new Effect(amountDifference, counting, runningLow),
        amountAfter,
        undoes,
        entryId,
        undone);
  }
}
