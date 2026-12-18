package dev.homestock.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.RSAKey;
import java.time.Instant;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** Java accepts only tokens meant for it, from the clients allowed to call it. */
class TokenCheckTest {
  static final RSAKey OTHER_KEY = TestTokens.newKey();

  final JwtDecoder decoder = decoder();

  @ParameterizedTest
  @ValueSource(strings = {"homestock-bff", "homestock-agent"})
  void acceptsTokenForJavaFromAllowedClient(String client) {
    var jwt = decoder.decode(TestTokens.token(c -> c.claim("azp", client)));

    assertThat(jwt.getSubject()).isEqualTo("user-1");
    assertThat(jwt.getClaimAsString("azp")).isEqualTo(client);
  }

  @Test
  void refusesTokenForAnotherService() {
    assertRefused(TestTokens.token(c -> c.audience("homestock-agent")));
  }

  @Test
  void refusesTokenFromAnotherClient() {
    assertRefused(TestTokens.token(c -> c.claim("azp", "homestock-web")));
  }

  @Test
  void refusesTokenWithoutCallingClient() {
    assertRefused(TestTokens.token(c -> c.claim("azp", null)));
  }

  @Test
  void refusesTokenWithoutSubject() {
    assertRefused(TestTokens.token(c -> c.subject(null)));
  }

  @Test
  void refusesTokenFromAnotherIssuer() {
    assertRefused(TestTokens.token(c -> c.issuer("http://localhost:8081/realms/other")));
  }

  @Test
  void refusesTokenExpiredBeyondTheClockTolerance() {
    assertRefused(
        TestTokens.token(c -> c.expirationTime(Date.from(Instant.now().minusSeconds(11)))));
  }

  @Test
  void acceptsTokenExpiredWithinTheClockTolerance() {
    var token = TestTokens.token(c -> c.expirationTime(Date.from(Instant.now().minusSeconds(5))));

    assertThat(decoder.decode(token).getSubject()).isEqualTo("user-1");
  }

  @Test
  void refusesTokenSignedByAnotherKey() {
    assertRefused(TestTokens.token(OTHER_KEY, c -> c));
  }

  void assertRefused(String token) {
    assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
  }

  static JwtDecoder decoder() {
    try {
      var decoder = NimbusJwtDecoder.withPublicKey(TestTokens.KEY.toRSAPublicKey()).build();
      decoder.setJwtValidator(TokenRules.forCore(TestTokens.ISSUER));
      return decoder;
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
