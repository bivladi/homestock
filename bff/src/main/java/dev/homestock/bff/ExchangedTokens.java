package dev.homestock.bff;

import java.util.concurrent.atomic.AtomicReference;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.TokenExchangeOAuth2AuthorizedClientProvider;
import org.springframework.security.oauth2.client.endpoint.RestClientTokenExchangeTokenResponseClient;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.util.LinkedMultiValueMap;

/**
 * Tokens for Java and Python, exchanged from the login token and kept in the session (ADR 4). The
 * session is stored in Postgres, so the tokens survive a restart and go at sign-out.
 */
@Configuration
class ExchangedTokens {

  /** In the session, not in memory as Spring Boot would keep them. */
  @Bean
  OAuth2AuthorizedClientRepository authorizedClientRepository() {
    return new HttpSessionOAuth2AuthorizedClientRepository();
  }

  @Bean
  OAuth2AuthorizedClientManager authorizedClientManager(
      ClientRegistrationRepository registrations, OAuth2AuthorizedClientRepository clients) {
    return manager(registrations, clients);
  }

  static OAuth2AuthorizedClientManager manager(
      ClientRegistrationRepository registrations, OAuth2AuthorizedClientRepository clients) {
    var self = new AtomicReference<OAuth2AuthorizedClientManager>();

    var exchange = new TokenExchangeOAuth2AuthorizedClientProvider();
    // The subject is the login token, refreshed first if it has expired.
    exchange.setSubjectTokenResolver(context -> {
      var login =
          self.get()
              .authorize(
                  OAuth2AuthorizeRequest.withClientRegistrationId(KeycloakRegistrations.LOGIN)
                      .principal(context.getPrincipal())
                      .build());
      return login == null ? null : login.getAccessToken();
    });
    var exchangeClient = new RestClientTokenExchangeTokenResponseClient();
    // Keycloak names the service by the audience; the scope adds the audience to the token.
    exchangeClient.addParametersConverter(request -> {
      var parameters = new LinkedMultiValueMap<String, String>();
      parameters.add("audience", request.getClientRegistration().getRegistrationId());
      return parameters;
    });
    exchange.setAccessTokenResponseClient(exchangeClient);

    var providers =
        OAuth2AuthorizedClientProviderBuilder.builder()
            .authorizationCode()
            .refreshToken()
            .provider(exchange)
            .build();
    var manager = new DefaultOAuth2AuthorizedClientManager(registrations, clients);
    manager.setAuthorizedClientProvider(providers);
    self.set(manager);
    return manager;
  }
}
