package dev.homestock.identity.infrastructure;

import dev.homestock.identity.domain.AppUser;
import dev.homestock.identity.domain.AppUserRepository;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class JpaAppUserRepository implements AppUserRepository {
  private final AppUserJpaRepository users;

  JpaAppUserRepository(AppUserJpaRepository users) {
    this.users = users;
  }

  @Override
  @Transactional
  public AppUser save(String issuer, String subject, String displayName, @Nullable String email) {
    users.upsert(issuer, subject, displayName, email);
    return users.getByIssuerAndSubject(issuer, subject).toDomain();
  }
}
