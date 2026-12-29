package dev.homestock.inventory.adapter.out.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * The name of a person who changed an item, read only. app_user belongs to the identity module. It
 * is read directly because the person may have left the household, so members do not have it.
 */
// Hibernate and queries read the fields, not Java code.
@SuppressWarnings("UnusedVariable")
@Entity
@Immutable
@Table(name = "app_user")
public class ActorEntity {
  @Id private UUID id;
  private String displayName;

  protected ActorEntity() {}
}
