package dev.homestock.bff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@BffTest
class SignOutTest {
  static volatile int keycloakStatus = 204;
  static final StubServer KEYCLOAK =
      new StubServer(seen -> new StubServer.Answer(keycloakStatus, "{}"));

  @Autowired MockMvc mvc;
  @Autowired ClientRegistrationRepository registrations;
  @Autowired OAuth2AuthorizedClientRepository clients;

  @DynamicPropertySource
  static void keycloak(DynamicPropertyRegistry registry) {
    registry.add("homestock.keycloak-url", KEYCLOAK::url);
  }

  @AfterEach
  void reset() {
    KEYCLOAK.seen.clear();
    keycloakStatus = 204;
  }

  @Test
  void signOutEndsKeycloaksSessionFromTheServer() throws Exception {
    var session = signedInSession("refresh-1");

    var location = signOut(session).getHeader("Location");

    assertThat(location).isEqualTo("/");
    assertThat(session.isInvalid()).isTrue();
    assertThat(KEYCLOAK.seen).hasSize(1);
    var call = KEYCLOAK.seen.getFirst();
    assertThat(call.method()).isEqualTo("POST");
    assertThat(call.path()).isEqualTo("/protocol/openid-connect/logout");
    assertThat(call.body())
        .contains(
            "client_id=homestock-bff", "client_secret=test-secret", "refresh_token=refresh-1");
  }

  @Test
  void browserNeverSeesAToken() throws Exception {
    var answer = signOut(signedInSession("refresh-1"));

    assertThat(answer.getHeaderNames())
        .allSatisfy(name ->
            assertThat(answer.getHeaders(name))
                .noneMatch(value ->
                    value.contains("eyJ")
                        || value.contains("id_token")
                        || value.contains("refresh")));
  }

  @Test
  void signOutWorksWhenKeycloakFails() throws Exception {
    keycloakStatus = 500;
    var session = signedInSession("refresh-1");

    assertThat(signOut(session).getHeader("Location")).isEqualTo("/");
    assertThat(session.isInvalid()).isTrue();
    assertThat(KEYCLOAK.seen).hasSize(1);
  }

  @Test
  void signOutWithoutCsrfTokenIsRefused() throws Exception {
    mvc.perform(post("/logout").with(oidcLogin())).andExpect(status().isForbidden());
  }

  private MockHttpSession signedInSession(String refreshToken) {
    var session = new MockHttpSession();
    var request = new MockHttpServletRequest();
    request.setSession(session);
    var token =
        new OAuth2AccessToken(
            OAuth2AccessToken.TokenType.BEARER,
            "login-token",
            Instant.now(),
            Instant.now().plusSeconds(300));
    var client =
        new OAuth2AuthorizedClient(
            registrations.findByRegistrationId("homestock"),
            "anna",
            token,
            new OAuth2RefreshToken(refreshToken, Instant.now()));
    clients.saveAuthorizedClient(
        client,
        new TestingAuthenticationToken("anna", null),
        request,
        new MockHttpServletResponse());
    return session;
  }

  private MockHttpServletResponse signOut(MockHttpSession session) throws Exception {
    Cookie csrf =
        mvc.perform(get("/actuator/health")).andReturn().getResponse().getCookie("XSRF-TOKEN");
    assertThat(csrf).isNotNull();
    return mvc.perform(
            post("/logout")
                .session(session)
                .with(
                    oidcLogin().clientRegistration(registrations.findByRegistrationId("homestock")))
                .cookie(csrf)
                .header("X-XSRF-TOKEN", csrf.getValue()))
        .andExpect(status().isAccepted())
        .andReturn()
        .getResponse();
  }
}
