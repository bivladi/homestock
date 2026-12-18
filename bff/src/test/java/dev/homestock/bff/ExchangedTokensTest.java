package dev.homestock.bff;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** The BFF's exchange with Keycloak, against a stand-in Keycloak. */
class ExchangedTokensTest {
  static final String EXCHANGE = "urn:ietf:params:oauth:grant-type:token-exchange";

  volatile int exchangedTokenSeconds = 300;
  final StubServer keycloak =
      new StubServer(seen -> {
        var form = form(seen.body());
        if ("refresh_token".equals(form.get("grant_type"))) {
          return new StubServer.Answer(
              200,
              """
              {"access_token":"login-token-2","token_type":"Bearer","expires_in":300,
               "refresh_token":"refresh-2"}\
              """);
        }
        return new StubServer.Answer(
            200,
            """
            {"access_token":"token-for-%s","token_type":"Bearer","expires_in":%d,
             "issued_token_type":"urn:ietf:params:oauth:token-type:access_token"}\
            """
                .formatted(form.get("audience"), exchangedTokenSeconds));
      });

  final ClientRegistrationRepository registrations =
      KeycloakRegistrations.repository(
          BffTest.ISSUER, keycloak.url() + "/realms/homestock", "test-secret");
  final HttpSessionOAuth2AuthorizedClientRepository clients =
      new HttpSessionOAuth2AuthorizedClientRepository();
  final OAuth2AuthorizedClientManager manager = ExchangedTokens.manager(registrations, clients);
  final MockHttpServletRequest request = new MockHttpServletRequest();
  final MockHttpServletResponse response = new MockHttpServletResponse();
  final TestingAuthenticationToken anna = new TestingAuthenticationToken("anna", null);

  @BeforeEach
  void signIn() {
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request, response));
    signedInWith(Instant.now().plusSeconds(300));
  }

  @AfterEach
  void stop() {
    RequestContextHolder.resetRequestAttributes();
    keycloak.close();
  }

  @Test
  void exchangesTheLoginTokenForOneMeantForJava() {
    assertThat(tokenFor("homestock-core")).isEqualTo("token-for-homestock-core");

    assertThat(keycloak.seen).hasSize(1);
    var exchange = keycloak.seen.getFirst();
    assertThat(exchange.path()).isEqualTo("/realms/homestock/protocol/openid-connect/token");
    assertThat(form(exchange.body()))
        .containsEntry("grant_type", EXCHANGE)
        .containsEntry("subject_token", "login-token")
        .containsEntry("subject_token_type", "urn:ietf:params:oauth:token-type:access_token")
        .containsEntry("scope", "homestock-core-access")
        .containsEntry("audience", "homestock-core");
    var credentials =
        Base64.getEncoder()
            .encodeToString("homestock-bff:test-secret".getBytes(StandardCharsets.UTF_8));
    assertThat(exchange.header("Authorization")).isEqualTo("Basic " + credentials);
  }

  @Test
  void exchangesForTheAgentWithItsOwnScope() {
    assertThat(tokenFor("homestock-agent")).isEqualTo("token-for-homestock-agent");

    assertThat(form(keycloak.seen.getFirst().body()))
        .containsEntry("scope", "homestock-agent-access")
        .containsEntry("audience", "homestock-agent");
  }

  @Test
  void keepsTheExchangedTokenInTheSession() {
    tokenFor("homestock-core");
    tokenFor("homestock-core");

    assertThat(keycloak.seen).hasSize(1);
    assertThat(request.getSession(false)).isNotNull();
  }

  @Test
  void exchangesAgainWhenTheTokenIsAboutToExpire() {
    exchangedTokenSeconds = 30;

    tokenFor("homestock-core");
    tokenFor("homestock-core");

    assertThat(keycloak.seen).hasSize(2);
  }

  @Test
  void refreshesAnExpiredLoginTokenBeforeExchangingIt() {
    signedInWith(Instant.now().minusSeconds(100));

    assertThat(tokenFor("homestock-core")).isEqualTo("token-for-homestock-core");

    assertThat(keycloak.seen).hasSize(2);
    assertThat(form(keycloak.seen.get(0).body()))
        .containsEntry("grant_type", "refresh_token")
        .containsEntry("refresh_token", "refresh-1");
    assertThat(form(keycloak.seen.get(1).body())).containsEntry("subject_token", "login-token-2");
  }

  String tokenFor(String service) {
    var client =
        manager.authorize(
            OAuth2AuthorizeRequest.withClientRegistrationId(service)
                .principal(anna)
                .attribute(HttpServletRequest.class.getName(), request)
                .attribute(HttpServletResponse.class.getName(), response)
                .build());
    assertThat(client).isNotNull();
    return client.getAccessToken().getTokenValue();
  }

  void signedInWith(Instant expiresAt) {
    var login =
        new OAuth2AuthorizedClient(
            registrations.findByRegistrationId("homestock"),
            "anna",
            new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER,
                "login-token",
                expiresAt.minusSeconds(300),
                expiresAt),
            new OAuth2RefreshToken("refresh-1", Instant.now().minusSeconds(10)));
    clients.saveAuthorizedClient(login, anna, request, response);
  }

  static Map<String, String> form(String body) {
    return Arrays.stream(body.split("&"))
        .map(pair -> pair.split("=", 2))
        .collect(
            Collectors.toMap(
                pair -> decode(pair[0]), pair -> pair.length > 1 ? decode(pair[1]) : ""));
  }

  static String decode(String value) {
    return URLDecoder.decode(value, StandardCharsets.UTF_8);
  }
}
