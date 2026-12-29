package dev.homestock.inventory.adapter.out.persistence.entity;

import dev.homestock.inventory.domain.model.Place;
import dev.homestock.inventory.domain.model.PlaceName;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Generated;
import org.jspecify.annotations.Nullable;

// Hibernate and queries read the fields, not Java code.
@SuppressWarnings("UnusedVariable")
@Entity
@Table(name = "place")
public class PlaceEntity {
  /** From the database, with uuidv7(). Null until saved. */
  @Id @Generated private @Nullable UUID id;

  private UUID householdId;
  private String name;
  private UUID idempotencyKey;

  /** Hibernate counts it up with every change. */
  @Version private long version;

  protected PlaceEntity() {}

  public PlaceEntity(UUID householdId, UUID idempotencyKey, PlaceName name) {
    this.householdId = householdId;
    this.idempotencyKey = idempotencyKey;
    this.name = name.value();
  }

  public void rename(PlaceName name) {
    this.name = name.value();
  }

  public UUID householdId() {
    return householdId;
  }

  public UUID id() {
    return Objects.requireNonNull(id, "not saved yet");
  }

  public Place place(long itemCount) {
    return new Place(id(), name, itemCount, version);
  }
}
