package dev.homestock.bff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;

@BffTest
class ReturnToPageTest {
  @Autowired MockMvc mvc;

  @Test
  void keepsAPathOnThisSite() {
    assertThat(ReturnToPage.safePath("/households/1?tab=members"))
        .isEqualTo("/households/1?tab=members");
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(
      strings = {
        "//evil.example",
        "https://evil.example",
        "/\\evil.example",
        "evil.example",
        "/%2F%2Fevil.example",
        "/\tevil",
        "javascript:alert(1)"
      })
  void anythingElseGoesToTheHomePage(String returnTo) {
    assertThat(ReturnToPage.safePath(returnTo)).isEqualTo("/");
  }

  @Test
  void signInRemembersThePage() throws Exception {
    var session =
        mvc.perform(
                get("/oauth2/authorization/homestock")
                    .queryParam("returnTo", "/households/1?tab=members"))
            .andReturn()
            .getRequest()
            .getSession(false);

    assertThat(session).isNotNull();
    assertThat(session.getAttribute(ReturnToPage.SESSION_ATTRIBUTE))
        .isEqualTo("/households/1?tab=members");
  }

  @Test
  void afterSignInGoesToTheRememberedPageOnce() throws Exception {
    var request = new MockHttpServletRequest();
    request.getSession().setAttribute(ReturnToPage.SESSION_ATTRIBUTE, "/households/1");
    var response = new MockHttpServletResponse();

    new ReturnToPage()
        .onAuthenticationSuccess(request, response, new TestingAuthenticationToken("anna", null));

    assertThat(response.getRedirectedUrl()).isEqualTo("/households/1");
    assertThat(request.getSession().getAttribute(ReturnToPage.SESSION_ATTRIBUTE)).isNull();
  }

  @Test
  void afterSignInWithoutPageGoesHome() throws Exception {
    var response = new MockHttpServletResponse();

    new ReturnToPage()
        .onAuthenticationSuccess(
            new MockHttpServletRequest(), response, new TestingAuthenticationToken("anna", null));

    assertThat(response.getRedirectedUrl()).isEqualTo("/");
  }
}
