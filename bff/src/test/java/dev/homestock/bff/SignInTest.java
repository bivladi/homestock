package dev.homestock.bff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.UriComponentsBuilder;

@BffTest
class SignInTest {
  @Autowired MockMvc mvc;

  @Test
  void signInGoesToKeycloakWithPkceAndOnlyTheLoginScopes() throws Exception {
    var location =
        mvc.perform(
                get("/oauth2/authorization/homestock")
                    .header("X-Forwarded-Host", "localhost:8080")
                    .header("X-Forwarded-Proto", "http"))
            .andExpect(status().is3xxRedirection())
            .andReturn()
            .getResponse()
            .getHeader("Location");

    assertThat(location).startsWith(BffTest.ISSUER + "/protocol/openid-connect/auth?");
    var query = UriComponentsBuilder.fromUriString(location).build(true).getQueryParams();
    assertThat(query.getFirst("client_id")).isEqualTo("homestock-bff");
    assertThat(query.getFirst("response_type")).isEqualTo("code");
    assertThat(query.getFirst("code_challenge_method")).isEqualTo("S256");
    assertThat(query.getFirst("code_challenge")).isNotBlank();
    assertThat(decode(query.getFirst("scope"))).isEqualTo("openid profile email");
    assertThat(decode(query.getFirst("redirect_uri")))
        .isEqualTo("http://localhost:8080/login/oauth2/code/homestock");
  }

  @Test
  void apiCallWithoutSessionGets401AndNoRedirect() throws Exception {
    for (var type : new MediaType[] {MediaType.APPLICATION_JSON, MediaType.TEXT_HTML}) {
      mvc.perform(get("/api/me").accept(type))
          .andExpect(status().isUnauthorized())
          .andExpect(header().doesNotExist("Location"));
    }
  }

  @Test
  void callsWithoutSessionCreateNone() throws Exception {
    for (var path : new String[] {"/api/me", "/api/agent/whoami", "/elsewhere"}) {
      var request = mvc.perform(get(path)).andReturn().getRequest();

      assertThat(request.getSession(false)).as(path).isNull();
    }
  }

  static String decode(String value) {
    return java.net.URLDecoder.decode(value, java.nio.charset.StandardCharsets.UTF_8);
  }
}
