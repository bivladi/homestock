package dev.homestock.bff;

import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.client.ClientAuthorizationException;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2Error;

/** Hands out "exchanged-for-<service>" instead of asking Keycloak, or fails when told to. */
@TestConfiguration
class FakeExchangedTokens {
  /** The OAuth2 error code Keycloak answers with, or null when it hands out tokens. */
  static volatile @Nullable String failing;

  @Bean
  @Primary
  OAuth2AuthorizedClientManager fakeAuthorizedClientManager(
      ClientRegistrationRepository registrations) {
    return request -> {
      var registration = registrations.findByRegistrationId(request.getClientRegistrationId());
      var error = failing;
      if (error != null) {
        throw new ClientAuthorizationException(
            new OAuth2Error(error), request.getClientRegistrationId());
      }
      var token =
          new OAuth2AccessToken(
              OAuth2AccessToken.TokenType.BEARER,
              "exchanged-for-" + request.getClientRegistrationId(),
              Instant.now(),
              Instant.now().plusSeconds(300));
      return new OAuth2AuthorizedClient(registration, request.getPrincipal().getName(), token);
    };
  }
}
