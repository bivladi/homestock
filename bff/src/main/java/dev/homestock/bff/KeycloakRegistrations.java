package dev.homestock.bff;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;

/**
 * The BFF's client in Keycloak, once for signing in and once per service it exchanges tokens for.
 * Built here rather than from Keycloak's discovery document, which a container could fetch only
 * from Keycloak's internal address, while the browser needs the public one.
 */
@Configuration
class KeycloakRegistrations {
  static final String LOGIN = "homestock";

  /** Each is named after the service's client in Keycloak, which is also the token's audience. */
  static final String CORE = "homestock-core";

  static final String AGENT = "homestock-agent";
  static final String CLIENT_ID = "homestock-bff";

  @Bean
  ClientRegistrationRepository clientRegistrationRepository(
      @Value("${homestock.issuer}") String issuer,
      @Value("${homestock.keycloak-url}") String keycloakUrl,
      @Value("${homestock.bff-client-secret}") String secret) {
    return repository(issuer, keycloakUrl, secret);
  }

  /**
   * @param issuer Keycloak's public address, which tokens name and the browser visits
   * @param keycloakUrl Keycloak's address as the BFF reaches it
   */
  static InMemoryClientRegistrationRepository repository(
      String issuer, String keycloakUrl, String secret) {
    var openIdConnect = keycloakUrl + "/protocol/openid-connect";
    var login =
        ClientRegistration.withRegistrationId(LOGIN)
            .clientId(CLIENT_ID)
            .clientSecret(secret)
            .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
            // Never an *-access scope: the login token must not be accepted by any service.
            .scope("openid", "profile", "email")
            .authorizationUri(issuer + "/protocol/openid-connect/auth")
            .tokenUri(openIdConnect + "/token")
            .jwkSetUri(openIdConnect + "/certs")
            .userInfoUri(openIdConnect + "/userinfo")
            .userNameAttributeName("sub")
            .issuerUri(issuer)
            .providerConfigurationMetadata(
                Map.of("end_session_endpoint", issuer + "/protocol/openid-connect/logout"))
            .clientName("Keycloak")
            .build();
    return new InMemoryClientRegistrationRepository(
        login, exchange(CORE, openIdConnect, secret), exchange(AGENT, openIdConnect, secret));
  }

  private static ClientRegistration exchange(String service, String openIdConnect, String secret) {
    return ClientRegistration.withRegistrationId(service)
        .clientId(CLIENT_ID)
        .clientSecret(secret)
        .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
        .authorizationGrantType(AuthorizationGrantType.TOKEN_EXCHANGE)
        .scope(service + "-access")
        .tokenUri(openIdConnect + "/token")
        .build();
  }
}
