package dev.homestock.identity.adapter.out.persistence.entity;

import dev.homestock.identity.domain.model.AppUser;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Generated;
import org.jspecify.annotations.Nullable;

/** Written only by AppUserJpaRepository.upsert. */
// Hibernate and queries read the fields, not Java code.
@SuppressWarnings("UnusedVariable")
@Entity
@Table(name = "app_user")
public class AppUserEntity {
  /** From the database, with uuidv7(). */
  @Id @Generated private UUID id;

  private String issuer;
  private String subject;
  private String displayName;
  private @Nullable String email;
  private Instant updatedAt;

  protected AppUserEntity() {}

  public AppUser toDomain() {
    return new AppUser(id, issuer, subject, displayName, email);
  }
}
