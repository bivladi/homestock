package dev.homestock.households.adapter.out.persistence.entity;

import dev.homestock.households.domain.enums.Role;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Generated;
import org.jspecify.annotations.Nullable;

// Hibernate and queries read the fields, not Java code.
@SuppressWarnings("UnusedVariable")
@Entity
@Table(name = "membership")
public class MembershipEntity {
  @EmbeddedId private MembershipId id;

  @Enumerated(EnumType.STRING)
  private Role role;

  /** From the database, with now(). Null until saved. */
  @Generated private @Nullable Instant joinedAt;

  protected MembershipEntity() {}

  public MembershipEntity(MembershipId id, Role role) {
    this.id = id;
    this.role = role;
  }

  public Role role() {
    return role;
  }

  public void changeRole(Role role) {
    this.role = role;
  }
}
