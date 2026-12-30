package dev.homestock.identity.application.service;

import dev.homestock.identity.application.port.in.CurrentUser;
import dev.homestock.identity.application.port.in.view.SignedInUser;
import dev.homestock.identity.application.port.out.AppUserStore;
import dev.homestock.identity.application.port.out.Caller;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Finds the user a token belongs to, and keeps name and email up to date with the token. */
@Service
class CurrentUserService implements CurrentUser {
  /**
   * The name of a user whose token has none. Never the email or the subject: other members see it.
   */
  private static final String UNNAMED = "Unnamed user";

  private final Caller caller;
  private final AppUserStore users;

  CurrentUserService(Caller caller, AppUserStore users) {
    this.caller = caller;
    this.users = users;
  }

  @Override
  @Transactional
  public UUID id() {
    return get().id();
  }

  @Override
  @Transactional
  public SignedInUser get() {
    var claims = caller.claims();
    var name = claims.name();
    var displayName = name == null || name.isBlank() ? UNNAMED : name;
    var user = users.save(claims.issuer(), claims.subject(), displayName, claims.email());
    return new SignedInUser(
        user.id(), user.displayName(), user.email(), claims.emailVerified(), claims.client());
  }
}
