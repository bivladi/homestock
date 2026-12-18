package dev.homestock.bff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@BffTest
@Import(FakeExchangedTokens.class)
class ServiceRoutesTest {
  static final StubServer CORE = new StubServer();
  static final StubServer AGENT = new StubServer();

  @Autowired MockMvc mvc;

  @DynamicPropertySource
  static void services(DynamicPropertyRegistry registry) {
    registry.add("homestock.core-url", CORE::url);
    registry.add("homestock.agent-url", AGENT::url);
  }

  @AfterEach
  void reset() {
    CORE.seen.clear();
    AGENT.seen.clear();
    FakeExchangedTokens.failing = null;
  }

  @Test
  void callToJavaCarriesTheTokenForJavaAndThePathUnchanged() throws Exception {
    mvc.perform(get("/api/me").queryParam("page", "2").with(oauth2Login()))
        .andExpect(status().isOk())
        .andExpect(content().json("{\"path\":\"/api/me\"}"));

    var seen = CORE.seen.getFirst();
    assertThat(seen.path()).isEqualTo("/api/me");
    assertThat(seen.query()).isEqualTo("page=2");
    assertThat(seen.header("Authorization")).isEqualTo("Bearer exchanged-for-homestock-core");
    assertThat(AGENT.seen).isEmpty();
  }

  @Test
  void callToTheAgentCarriesTheTokenForTheAgent() throws Exception {
    mvc.perform(get("/api/agent/whoami").with(oauth2Login())).andExpect(status().isOk());

    var seen = AGENT.seen.getFirst();
    assertThat(seen.path()).isEqualTo("/api/agent/whoami");
    assertThat(seen.header("Authorization")).isEqualTo("Bearer exchanged-for-homestock-agent");
    assertThat(CORE.seen).isEmpty();
  }

  @Test
  void browserCookiesAndHeadersStayInTheBff() throws Exception {
    mvc.perform(
            get("/api/me")
                .with(oauth2Login())
                .cookie(new Cookie("SESSION", "session-id"), new Cookie("XSRF-TOKEN", "csrf"))
                .header("X-XSRF-TOKEN", "csrf")
                .header("Authorization", "Bearer from-the-browser"))
        .andExpect(status().isOk());

    var seen = CORE.seen.getFirst();
    assertThat(seen.header("Cookie")).isEmpty();
    assertThat(seen.header("X-xsrf-token")).isEmpty();
    assertThat(seen.header("Authorization")).isEqualTo("Bearer exchanged-for-homestock-core");
  }

  @Test
  void refusedExchangeGives401AndEndsTheSession() throws Exception {
    FakeExchangedTokens.failing = "invalid_grant";
    var session = new MockHttpSession();

    mvc.perform(get("/api/me").session(session).with(oauth2Login()))
        .andExpect(status().isUnauthorized());

    assertThat(session.isInvalid()).isTrue();
    assertThat(CORE.seen).isEmpty();
  }

  @Test
  void keycloakNotAnsweringGives503AndKeepsTheSession() throws Exception {
    // Spring reports a failed call to Keycloak (down, timeout, 5xx) with this code.
    FakeExchangedTokens.failing = "invalid_token_response";
    var session = new MockHttpSession();

    mvc.perform(get("/api/me").session(session).with(oauth2Login()))
        .andExpect(status().isServiceUnavailable());

    assertThat(session.isInvalid()).isFalse();
    assertThat(CORE.seen).isEmpty();
  }
}
