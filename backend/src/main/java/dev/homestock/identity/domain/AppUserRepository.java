package dev.homestock.identity.domain;

import org.jspecify.annotations.Nullable;

public interface AppUserRepository {

  /** Creates the user, or refreshes name and email if the user exists. */
  AppUser save(String issuer, String subject, String displayName, @Nullable String email);
}
