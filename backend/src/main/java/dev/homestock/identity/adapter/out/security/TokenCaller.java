package dev.homestock.identity.adapter.out.security;

import dev.homestock.identity.application.port.out.Caller;
import dev.homestock.identity.application.port.out.CallerClaims;
import java.util.Objects;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Reads the caller from the token of the current request. */
@Component
class TokenCaller implements Caller {
  @Override
  public CallerClaims claims() {
    var token = token();
    // TokenRules has made sure that issuer, subject and client exist.
    return new CallerClaims(
        Objects.requireNonNull(token.getIssuer(), "issuer").toString(),
        Objects.requireNonNull(token.getSubject(), "subject"),
        token.getClaimAsString("name"),
        token.getClaimAsString("email"),
        // Missing means not verified.
        Boolean.TRUE.equals(token.getClaimAsBoolean("email_verified")),
        Objects.requireNonNull(token.getClaimAsString("azp"), "azp"));
  }

  private static Jwt token() {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication != null && authentication.getPrincipal() instanceof Jwt token) {
      return token;
    }
    throw new IllegalStateException("No token in this request");
  }
}
