package dev.homestock.households.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.households.domain.enums.InvitationStatus;
import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.exception.InvitationNotValidException;
import dev.homestock.households.domain.exception.WrongAccountException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class InvitationTest {
  static final Instant EXPIRES = Instant.parse("2026-12-31T12:00:00Z");
  static final Instant BEFORE = EXPIRES.minusMillis(1);

  @Test
  void usableWhilePendingAndNotExpired() {
    assertThat(invitation(InvitationStatus.PENDING).usable(BEFORE)).isTrue();
  }

  @Test
  void notUsableAtExactlyExpiry() {
    assertThat(invitation(InvitationStatus.PENDING).usable(EXPIRES)).isFalse();
  }

  @ParameterizedTest
  @EnumSource(names = {"REVOKED", "ACCEPTED"})
  void notUsableWhenRevokedOrAccepted(InvitationStatus status) {
    assertThat(invitation(status).usable(BEFORE)).isFalse();
  }

  @Test
  void acceptableByTheSameAddressInAnyCase() {
    var invitation = invitation(InvitationStatus.PENDING);

    assertThatCode(() -> invitation.checkAcceptableBy("KIM@Example.com", true, BEFORE))
        .doesNotThrowAnyException();
  }

  @Test
  void refusesAnotherAddress() {
    var invitation = invitation(InvitationStatus.PENDING);

    assertThatThrownBy(() -> invitation.checkAcceptableBy("ben@example.com", true, BEFORE))
        .isInstanceOf(WrongAccountException.class);
    // An address we would not invite is another address too, not an error of its own.
    assertThatThrownBy(() -> invitation.checkAcceptableBy("kim@localhost", true, BEFORE))
        .isInstanceOf(WrongAccountException.class);
  }

  @Test
  void refusesAnUnverifiedAddress() {
    var invitation = invitation(InvitationStatus.PENDING);

    assertThatThrownBy(() -> invitation.checkAcceptableBy("kim@example.com", false, BEFORE))
        .isInstanceOf(WrongAccountException.class);
  }

  @Test
  void refusesNoAddress() {
    var invitation = invitation(InvitationStatus.PENDING);

    assertThatThrownBy(() -> invitation.checkAcceptableBy(null, true, BEFORE))
        .isInstanceOf(WrongAccountException.class);
  }

  @Test
  void anInvalidInvitationSaysSoBeforeTheAddress() {
    var invitation = invitation(InvitationStatus.PENDING);

    assertThatThrownBy(() -> invitation.checkAcceptableBy("ben@example.com", true, EXPIRES))
        .isInstanceOf(InvitationNotValidException.class);
  }

  private static Invitation invitation(InvitationStatus status) {
    return new Invitation(
        UUID.randomUUID(),
        UUID.randomUUID(),
        new EmailAddress("kim@example.com"),
        Role.MEMBER,
        status,
        UUID.randomUUID(),
        EXPIRES);
  }
}
