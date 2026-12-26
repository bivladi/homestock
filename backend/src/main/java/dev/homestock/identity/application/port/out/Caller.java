package dev.homestock.identity.application.port.out;

/** Who calls, as the identity provider describes them. */
public interface Caller {
  /** Fails when the current request did not pass the token check. */
  CallerClaims claims();
}
