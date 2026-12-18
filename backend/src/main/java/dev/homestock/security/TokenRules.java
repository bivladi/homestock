package dev.homestock.security;

import java.time.Duration;
import java.util.Set;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;

/** Which tokens Java accepts: see section 3.3 of docs/specs/001-foundation.md. */
public final class TokenRules {
  static final String AUDIENCE = "homestock-core";
  static final Set<String> CALLING_CLIENTS = Set.of("homestock-bff", "homestock-agent");
  static final Duration CLOCK_TOLERANCE = Duration.ofSeconds(10);

  private TokenRules() {}

  public static OAuth2TokenValidator<Jwt> forCore(String issuer) {
    return new DelegatingOAuth2TokenValidator<>(
        new JwtTimestampValidator(CLOCK_TOLERANCE),
        new JwtIssuerValidator(issuer),
        new JwtClaimValidator<String>("sub", subject -> !subject.isBlank()),
        TokenRules::hasAudience,
        new JwtClaimValidator<String>("azp", CALLING_CLIENTS::contains));
  }

  private static OAuth2TokenValidatorResult hasAudience(Jwt jwt) {
    var audience = jwt.getAudience();
    if (audience != null && audience.contains(AUDIENCE)) {
      return OAuth2TokenValidatorResult.success();
    }
    return OAuth2TokenValidatorResult.failure(
        new OAuth2Error("invalid_token", "The token is not meant for " + AUDIENCE, null));
  }
}
