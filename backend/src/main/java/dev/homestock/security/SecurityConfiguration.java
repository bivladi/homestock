package dev.homestock.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

/** Every call needs a token meant for Java, except the health check. Java keeps no session. */
@Configuration
class SecurityConfiguration {

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    return http.authorizeHttpRequests(requests ->
            requests
                .requestMatchers("/actuator/health/**", "/actuator/health")
                .permitAll()
                .anyRequest()
                .authenticated())
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        // No cookies, so no forged requests from a browser.
        .csrf(csrf -> csrf.disable())
        .oauth2ResourceServer(server -> server.jwt(Customizer.withDefaults()))
        .build();
  }

  /** Keys come from Keycloak's internal address, while tokens name its public address. */
  @Bean
  JwtDecoder jwtDecoder(
      @Value("${homestock.issuer}") String issuer,
      @Value("${homestock.keycloak-url}") String keycloakUrl) {
    var decoder =
        NimbusJwtDecoder.withJwkSetUri(keycloakUrl + "/protocol/openid-connect/certs").build();
    decoder.setJwtValidator(TokenRules.forCore(issuer));
    return decoder;
  }
}
