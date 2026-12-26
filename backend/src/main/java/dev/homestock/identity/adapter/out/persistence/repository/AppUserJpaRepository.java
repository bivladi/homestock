package dev.homestock.identity.adapter.out.persistence.repository;

import dev.homestock.identity.adapter.out.persistence.entity.AppUserEntity;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AppUserJpaRepository extends JpaRepository<AppUserEntity, UUID> {
  /** One statement, so two first calls at the same moment cannot create two users. */
  @Modifying
  @Query(
      """
      insert into AppUserEntity (issuer, subject, displayName, email, updatedAt)
      values (:issuer, :subject, :displayName, :email, instant)
      on conflict (issuer, subject) do update
        set displayName = excluded.displayName,
            email = excluded.email,
            updatedAt = excluded.updatedAt
      """)
  void upsert(String issuer, String subject, String displayName, @Nullable String email);

  AppUserEntity getByIssuerAndSubject(String issuer, String subject);
}
