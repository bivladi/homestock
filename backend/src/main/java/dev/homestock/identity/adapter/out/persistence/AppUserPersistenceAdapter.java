package dev.homestock.identity.adapter.out.persistence;

import dev.homestock.identity.adapter.out.persistence.repository.AppUserJpaRepository;
import dev.homestock.identity.application.port.out.AppUserStore;
import dev.homestock.identity.domain.model.AppUser;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
class AppUserPersistenceAdapter implements AppUserStore {
  private final AppUserJpaRepository users;

  AppUserPersistenceAdapter(AppUserJpaRepository users) {
    this.users = users;
  }

  @Override
  public AppUser save(String issuer, String subject, String displayName, @Nullable String email) {
    users.upsert(issuer, subject, displayName, email);
    return users.getByIssuerAndSubject(issuer, subject).toDomain();
  }
}
