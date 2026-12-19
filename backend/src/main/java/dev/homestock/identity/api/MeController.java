package dev.homestock.identity.api;

import dev.homestock.contract.Me;
import dev.homestock.contract.MeApi;
import dev.homestock.identity.application.CurrentUserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController implements MeApi {
  private final CurrentUserService currentUser;

  MeController(CurrentUserService currentUser) {
    this.currentUser = currentUser;
  }

  /** The signed-in user, and the application that called on their behalf. */
  @Override
  public ResponseEntity<Me> getMe() {
    var token = CurrentUserService.token();
    var user = currentUser.fromToken(token);
    return ResponseEntity.ok(
        new Me(user.id(), user.displayName(), user.email(), token.getClaimAsString("azp")));
  }
}
