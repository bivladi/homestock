package dev.homestock.households.adapter.out.persistence.entity;

import dev.homestock.households.domain.model.HouseholdDetails;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

// Hibernate and queries read the fields, not Java code.
@SuppressWarnings("UnusedVariable")
@Entity
@Table(name = "household")
public class HouseholdEntity {
  /** From the database, with uuidv7(). Null until saved. */
  @Id @Generated private @Nullable UUID id;

  private String name;
  private String timezone;

  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(length = 3)
  private String currency;

  /** Hibernate counts it up with every change, and refuses a change based on an old one. */
  @Version private long version;

  protected HouseholdEntity() {}

  public HouseholdEntity(HouseholdDetails details) {
    this.name = details.name();
    this.timezone = details.timezone();
    this.currency = details.currency();
  }

  public void change(HouseholdDetails details) {
    this.name = details.name();
    this.timezone = details.timezone();
    this.currency = details.currency();
  }

  public UUID id() {
    return Objects.requireNonNull(id, "not saved yet");
  }

  public long version() {
    return version;
  }
}
