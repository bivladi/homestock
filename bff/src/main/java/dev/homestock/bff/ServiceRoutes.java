package dev.homestock.bff;

import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.removeRequestHeader;
import static org.springframework.cloud.gateway.server.mvc.filter.BeforeFilterFunctions.uri;
import static org.springframework.cloud.gateway.server.mvc.filter.TokenRelayFilterFunctions.tokenRelay;
import static org.springframework.cloud.gateway.server.mvc.handler.GatewayRouterFunctions.route;
import static org.springframework.cloud.gateway.server.mvc.handler.HandlerFunctions.http;
import static org.springframework.web.servlet.function.RequestPredicates.path;

import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.web.servlet.function.HandlerFilterFunction;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * Forwards /api/agent/** to Python and every other /api/** to Java, with the path unchanged and a
 * token exchanged for that service (spec 3.4).
 */
@Configuration
class ServiceRoutes {
  private static final Logger log = LoggerFactory.getLogger(ServiceRoutes.class);

  /** Keycloak's answers that mean the sign-in itself is over, not that Keycloak failed. */
  private static final Set<String> SIGN_IN_OVER = Set.of("invalid_grant", "invalid_token");

  @Bean
  RouterFunction<ServerResponse> apiRoutes(
      @Value("${homestock.core-url}") String coreUrl,
      @Value("${homestock.agent-url}") String agentUrl) {
    return forward("agent", path("/api/agent/**"), agentUrl, KeycloakRegistrations.AGENT)
        .and(forward("core", path("/api/**"), coreUrl, KeycloakRegistrations.CORE));
  }

  private static RouterFunction<ServerResponse> forward(
      String name,
      org.springframework.web.servlet.function.RequestPredicate paths,
      String target,
      String service) {
    return route(name)
        .route(paths, http())
        .before(uri(target))
        // What the browser sends for the BFF stays in the BFF.
        .before(removeRequestHeader("Cookie"))
        .before(removeRequestHeader("X-XSRF-TOKEN"))
        .before(removeRequestHeader("Authorization"))
        .filter(exchangedToken(service))
        .build();
  }

  /**
   * Sends the token for the service. When Keycloak refuses to refresh or exchange, the answer is
   * 401 and the session ends. When Keycloak fails in another way, the answer is 503 and the session
   * stays, so an outage does not sign everyone out.
   */
  private static HandlerFilterFunction<ServerResponse, ServerResponse> exchangedToken(
      String service) {
    var relay = tokenRelay(service);
    return (request, next) -> {
      try {
        return relay.filter(request, next);
      } catch (OAuth2AuthorizationException error) {
        var code = error.getError().getErrorCode();
        log.warn("Keycloak gave no token for {}: {}", service, code);
        return SIGN_IN_OVER.contains(code)
            ? signInAgain(request)
            : ServerResponse.status(HttpStatus.SERVICE_UNAVAILABLE).build();
      }
    };
  }

  /** Keycloak refused to refresh or exchange: the sign-in is over. */
  private static ServerResponse signInAgain(ServerRequest request) {
    var session = request.servletRequest().getSession(false);
    if (session != null) {
      session.invalidate();
    }
    return ServerResponse.status(HttpStatus.UNAUTHORIZED).build();
  }
}
