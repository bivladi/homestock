package dev.homestock.bff;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.savedrequest.NullRequestCache;

/** Sign-in, sign-out and CSRF protection. Spec 2.1 and 3.4. */
@Configuration
class SecurityConfiguration {

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      ClientRegistrationRepository registrations,
      OAuth2AuthorizedClientRepository clients,
      @Value("${homestock.keycloak-url}") String keycloakUrl)
      throws Exception {
    var signOut = new SignOut(clients, keycloakUrl);
    return http.authorizeHttpRequests(requests ->
            requests
                .requestMatchers("/actuator/health", "/actuator/health/**")
                .permitAll()
                .anyRequest()
                .authenticated())
        .oauth2Login(login ->
            login
                .authorizationEndpoint(
                    endpoint -> endpoint.authorizationRequestResolver(signIn(registrations)))
                .successHandler(new ReturnToPage())
                .failureUrl("/"))
        // The BFF serves no pages: a call without a session gets 401, never a redirect.
        .exceptionHandling(errors ->
            errors.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
        // Returning to a page after sign-in is ReturnToPage's job. Spring would otherwise keep each
        // refused request in a new session, so anyone could fill the session table.
        .requestCache(cache -> cache.requestCache(new NullRequestCache()))
        // The token travels in a cookie that the web app reads and sends back as X-XSRF-TOKEN.
        .csrf(csrf -> csrf.spa())
        .logout(logout -> logout.addLogoutHandler(signOut).logoutSuccessHandler(signOut))
        .build();
  }

  /** Signing in uses PKCE, and remembers the page to return to. */
  private static OAuth2AuthorizationRequestResolver signIn(
      ClientRegistrationRepository registrations) {
    var resolver =
        new DefaultOAuth2AuthorizationRequestResolver(registrations, "/oauth2/authorization");
    resolver.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce());
    return new OAuth2AuthorizationRequestResolver() {
      @Override
      public @Nullable OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        return remembered(request, resolver.resolve(request));
      }

      @Override
      public @Nullable OAuth2AuthorizationRequest resolve(
          HttpServletRequest request, String clientRegistrationId) {
        return remembered(request, resolver.resolve(request, clientRegistrationId));
      }
    };
  }

  private static @Nullable OAuth2AuthorizationRequest remembered(
      HttpServletRequest request, @Nullable OAuth2AuthorizationRequest signIn) {
    if (signIn != null) {
      ReturnToPage.remember(request);
    }
    return signIn;
  }
}
