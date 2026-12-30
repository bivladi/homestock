package dev.homestock.identity.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.homestock.identity.application.port.in.view.SignedInUser;
import dev.homestock.identity.application.port.out.CallerClaims;
import dev.homestock.identity.domain.model.AppUser;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class CurrentUserServiceTest {
  static final UUID ID = UUID.randomUUID();
  static final String EMAIL = "anna@example.com";

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "  "})
  void aMissingOrBlankNameBecomesUnnamedUser(@Nullable String name) {
    assertThat(signedIn(name).name()).isEqualTo("Unnamed user");
  }

  @Test
  void aNameIsKept() {
    assertThat(signedIn("Anna"))
        .isEqualTo(new SignedInUser(ID, "Anna", EMAIL, true, "homestock-bff"));
  }

  /** Other members see the name. */
  @Test
  void neverPassesTheEmailAsTheName() {
    assertThat(signedIn(null).name()).doesNotContain("anna", "subject");
    assertThat(signedIn(null).email()).isEqualTo(EMAIL);
  }

  /** The user the service returns when the token has this name and the store saves as asked. */
  private static SignedInUser signedIn(@Nullable String name) {
    var claims = new CallerClaims("issuer", "subject", name, EMAIL, true, "homestock-bff");
    var service =
        new CurrentUserService(
            () -> claims,
            (issuer, subject, displayName, email) ->
                new AppUser(ID, issuer, subject, displayName, email));
    return service.get();
  }
}
