package dev.homestock.identity.adapter.in.web;

import dev.homestock.contract.Me;
import dev.homestock.contract.MeApi;
import dev.homestock.identity.application.port.in.CurrentUser;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController implements MeApi {
  private final CurrentUser currentUser;
  private final MeWebMapper mapper;

  MeController(CurrentUser currentUser, MeWebMapper mapper) {
    this.currentUser = currentUser;
    this.mapper = mapper;
  }

  /** The signed-in user, and the application that called on their behalf. */
  @Override
  public ResponseEntity<Me> getMe() {
    return ResponseEntity.ok(mapper.me(currentUser.get()));
  }
}
