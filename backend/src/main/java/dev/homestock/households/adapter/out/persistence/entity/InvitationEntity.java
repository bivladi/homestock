package dev.homestock.households.adapter.out.persistence.entity;

import dev.homestock.households.domain.enums.InvitationStatus;
import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.model.EmailAddress;
import dev.homestock.households.domain.model.Invitation;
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
@Table(name = "invitation")
public class InvitationEntity {
  /** From the database, with uuidv7(). Null until saved. */
  @Id @Generated private @Nullable UUID id;

  private UUID householdId;
  private String email;

  @Enumerated(EnumType.STRING)
  private Role role;

  /** SHA-256 of the token in the link. Null until the first email is sent. */
  private byte @Nullable [] tokenHash;

  @Enumerated(EnumType.STRING)
  private InvitationStatus status;

  private UUID invitedBy;

  /** From the database, with now(). Null until saved. */
  @Generated private @Nullable Instant createdAt;

  private Instant expiresAt;

  protected InvitationEntity() {}

  public InvitationEntity(
      UUID householdId, EmailAddress email, Role role, UUID invitedBy, Instant expiresAt) {
    this.householdId = householdId;
    this.email = email.value();
    this.role = role;
    this.status = InvitationStatus.PENDING;
    this.invitedBy = invitedBy;
    this.expiresAt = expiresAt;
  }

  public void changeStatus(InvitationStatus status) {
    this.status = status;
  }

  public Invitation toDomain() {
    return new Invitation(
        Objects.requireNonNull(id, "not saved yet"),
        householdId,
        new EmailAddress(email),
        role,
        status,
        invitedBy,
        expiresAt);
  }
}
