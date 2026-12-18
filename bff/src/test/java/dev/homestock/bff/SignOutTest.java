package dev.homestock.bff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.UriComponentsBuilder;

@BffTest
class SignOutTest {
  @Autowired MockMvc mvc;
  @Autowired ClientRegistrationRepository registrations;

  @Test
  void signOutEndsTheSessionAndPointsToKeycloaksSignOut() throws Exception {
    var session = new MockHttpSession();
    var login =
        oidcLogin()
            .clientRegistration(registrations.findByRegistrationId("homestock"))
            .idToken(token -> token.tokenValue("id-token-1"));

    var csrf =
        mvc.perform(get("/actuator/health")).andReturn().getResponse().getCookie("XSRF-TOKEN");
    assertThat(csrf).isNotNull();

    var location =
        mvc.perform(
                post("/logout")
                    .session(session)
                    .with(login)
                    .cookie(csrf)
                    .header("X-XSRF-TOKEN", csrf.getValue())
                    .header("X-Forwarded-Host", "localhost:8080")
                    .header("X-Forwarded-Proto", "http"))
            .andExpect(status().isAccepted())
            .andReturn()
            .getResponse()
            .getHeader("Location");

    assertThat(location).startsWith(BffTest.ISSUER + "/protocol/openid-connect/logout?");
    var query = UriComponentsBuilder.fromUriString(location).build(true).getQueryParams();
    assertThat(query.getFirst("id_token_hint")).isEqualTo("id-token-1");
    assertThat(SignInTest.decode(query.getFirst("post_logout_redirect_uri")))
        .isEqualTo("http://localhost:8080/");
    assertThat(session.isInvalid()).isTrue();
  }

  @Test
  void signOutWithoutCsrfTokenIsRefused() throws Exception {
    mvc.perform(post("/logout").with(oidcLogin())).andExpect(status().isForbidden());
  }
}
