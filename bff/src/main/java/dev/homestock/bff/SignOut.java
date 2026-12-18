package dev.homestock.bff;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.oidc.web.logout.OidcClientInitiatedLogoutSuccessHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

/**
 * Ends the Keycloak session too. The web app signs out with a request in the background, which
 * cannot follow a redirect to another site, so the answer is 202 with Keycloak's sign-out address
 * in {@code Location}, and the web app goes there.
 */
class SignOut extends OidcClientInitiatedLogoutSuccessHandler {

  SignOut(ClientRegistrationRepository registrations) {
    super(registrations);
    setPostLogoutRedirectUri("{baseUrl}/");
  }

  @Override
  public void onLogoutSuccess(
      HttpServletRequest request,
      HttpServletResponse response,
      @Nullable Authentication authentication) {
    response.setStatus(HttpStatus.ACCEPTED.value());
    response.setHeader(HttpHeaders.LOCATION, determineTargetUrl(request, response, authentication));
  }
}
