package dev.homestock.identity.application.port.out;

import dev.homestock.identity.domain.model.AppUser;
import org.jspecify.annotations.Nullable;

/** Keeps users. Every call needs a running transaction. */
public interface AppUserStore {

  /** Creates the user, or refreshes name and email if the user exists. */
  AppUser save(String issuer, String subject, String displayName, @Nullable String email);
}
