package dev.homestock.bff;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Ends the Keycloak session from the server, with the session's refresh token, so no token travels
 * through the browser (spec 3.4). Then the BFF session ends, and the answer is 202 with {@code
 * Location: /}, where the web app goes.
 *
 * <p>When Keycloak cannot be reached, the BFF session still ends: the person asked to sign out.
 */
class SignOut implements LogoutHandler, LogoutSuccessHandler {
  private static final Logger log = LoggerFactory.getLogger(SignOut.class);

  private final OAuth2AuthorizedClientRepository clients;
  private final String logoutUrl;
  private final RestClient keycloak = RestClient.create();

  /**
   * @param keycloakUrl Keycloak's address as the BFF reaches it
   */
  SignOut(OAuth2AuthorizedClientRepository clients, String keycloakUrl) {
    this.clients = clients;
    this.logoutUrl = keycloakUrl + "/protocol/openid-connect/logout";
  }

  /** Runs before the session ends, while it still holds the refresh token. */
  @Override
  public void logout(
      HttpServletRequest request,
      HttpServletResponse response,
      @Nullable Authentication authentication) {
    if (authentication == null) {
      return;
    }
    OAuth2AuthorizedClient client =
        clients.loadAuthorizedClient(KeycloakRegistrations.LOGIN, authentication, request);
    var refreshToken = client == null ? null : client.getRefreshToken();
    if (client == null || refreshToken == null) {
      return;
    }
    var registration = client.getClientRegistration();
    var form = new LinkedMultiValueMap<String, String>();
    form.add("client_id", registration.getClientId());
    form.add("client_secret", registration.getClientSecret());
    form.add("refresh_token", refreshToken.getTokenValue());
    try {
      keycloak
          .post()
          .uri(logoutUrl)
          .contentType(MediaType.APPLICATION_FORM_URLENCODED)
          .body(form)
          .retrieve()
          .toBodilessEntity();
    } catch (RestClientException error) {
      log.warn("Keycloak did not end the session: {}", error.getClass().getSimpleName());
    }
  }

  @Override
  public void onLogoutSuccess(
      HttpServletRequest request,
      HttpServletResponse response,
      @Nullable Authentication authentication) {
    response.setStatus(HttpStatus.ACCEPTED.value());
    response.setHeader(HttpHeaders.LOCATION, "/");
  }
}
