package dev.homestock.households.adapter.out.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * The display name of a user, read only. app_user belongs to the identity module. Both tables are
 * in the core schema, and this is the only place outside identity that reads it.
 */
// Hibernate and queries read the fields, not Java code.
@SuppressWarnings("UnusedVariable")
@Entity
@Immutable
@Table(name = "app_user")
public class MemberNameEntity {
  @Id private UUID id;
  private String displayName;

  protected MemberNameEntity() {}
}
