package dev.homestock.identity.application.port.in;

import dev.homestock.identity.application.port.in.view.SignedInUser;
import java.util.UUID;

/**
 * The user of the current request. Both methods create the user on their first call, and keep name
 * and email up to date with the token. Only for requests that passed the token check.
 */
public interface CurrentUser {
  /** Our id of the user, not the identity provider's. */
  UUID id();

  SignedInUser get();
}
