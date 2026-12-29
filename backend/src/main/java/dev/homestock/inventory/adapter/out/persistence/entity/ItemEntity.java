package dev.homestock.inventory.adapter.out.persistence.entity;

import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ItemDetails;
import dev.homestock.inventory.domain.model.NewItem;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.Generated;
import org.jspecify.annotations.Nullable;

// Hibernate and queries read the fields, not Java code.
@SuppressWarnings("UnusedVariable")
@Entity
@Table(name = "item")
public class ItemEntity {
  /** From the database, with uuidv7(). Null until saved. */
  @Id @Generated private @Nullable UUID id;

  private UUID householdId;
  private String name;
  private @Nullable String unit;
  private @Nullable Integer amount;
  private int minimum;
  private @Nullable Instant removedAt;

  /** Hibernate counts it up with every change, also when only the places change. */
  @Version private long version;

  /** Ids only: an item never needs more of a place. */
  @ElementCollection
  @CollectionTable(name = "item_place", joinColumns = @JoinColumn(name = "item_id"))
  @Column(name = "place_id")
  private Set<UUID> placeIds = new HashSet<>();

  protected ItemEntity() {}

  public ItemEntity(UUID householdId, NewItem item) {
    this.householdId = householdId;
    this.amount = item.amount();
    this.name = item.details().name();
    this.unit = item.details().unit();
    this.minimum = item.details().minimum();
    this.placeIds.addAll(item.placeIds());
  }

  public void change(ItemDetails details, Set<UUID> places) {
    name = details.name();
    unit = details.unit();
    minimum = details.minimum();
    placeIds.retainAll(places);
    placeIds.addAll(places);
  }

  public void remove(Instant now) {
    removedAt = now;
  }

  public Item item() {
    return new Item(
        Objects.requireNonNull(id, "not saved yet"),
        new ItemDetails(name, unit, minimum),
        amount,
        false,
        Set.copyOf(placeIds),
        version);
  }
}
