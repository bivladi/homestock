package dev.homestock.bff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oauth2Login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@BffTest
@Import(FakeExchangedTokens.class)
class CsrfTest {
  static final StubServer CORE = new StubServer();

  @Autowired MockMvc mvc;

  @DynamicPropertySource
  static void services(DynamicPropertyRegistry registry) {
    registry.add("homestock.core-url", CORE::url);
  }

  @Test
  void aReadSetsACsrfCookieThatScriptsCanRead() throws Exception {
    var cookie =
        mvc.perform(get("/api/me").with(oauth2Login()))
            .andReturn()
            .getResponse()
            .getCookie("XSRF-TOKEN");

    assertThat(cookie).isNotNull();
    assertThat(cookie.isHttpOnly()).isFalse();
    assertThat(cookie.getPath()).isEqualTo("/");
  }

  @Test
  void aChangeWithoutTheHeaderIsRefused() throws Exception {
    CORE.seen.clear();

    mvc.perform(post("/api/me").with(oauth2Login())).andExpect(status().isForbidden());

    assertThat(CORE.seen).isEmpty();
  }

  @Test
  void aChangeWithTheCookieValueInTheHeaderPasses() throws Exception {
    var cookie =
        mvc.perform(get("/api/me").with(oauth2Login()))
            .andReturn()
            .getResponse()
            .getCookie("XSRF-TOKEN");
    assertThat(cookie).isNotNull();

    mvc.perform(
            post("/api/me")
                .with(oauth2Login())
                .cookie(cookie)
                .header("X-XSRF-TOKEN", cookie.getValue()))
        .andExpect(status().isOk());
  }
}
