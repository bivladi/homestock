package dev.homestock.identity.api;

import dev.homestock.identity.application.CurrentUserService;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {
  private final CurrentUserService currentUser;

  MeController(CurrentUserService currentUser) {
    this.currentUser = currentUser;
  }

  /** The signed-in user, and the application that called on their behalf. */
  @GetMapping("/api/me")
  Me me(@AuthenticationPrincipal Jwt token) {
    var user = currentUser.fromToken(token);
    return new Me(user.id(), user.displayName(), user.email(), token.getClaimAsString("azp"));
  }

  record Me(UUID id, String name, @Nullable String email, @Nullable String client) {}
}
