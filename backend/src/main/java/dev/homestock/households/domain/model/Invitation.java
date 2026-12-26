package dev.homestock.households.domain.model;

import dev.homestock.households.domain.enums.InvitationStatus;
import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.exception.InvitationNotValidException;
import dev.homestock.households.domain.exception.WrongAccountException;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** An invitation to join a household with a role: spec 2.4. */
public record Invitation(
    UUID id,
    UUID householdId,
    EmailAddress email,
    Role role,
    InvitationStatus status,
    UUID invitedBy,
    Instant expiresAt) {
  public static final Duration VALID_FOR = Duration.ofDays(7);

  /** How many usable invitations a household may have at once. */
  public static final int MAX_PENDING = 20;

  public boolean usable(Instant now) {
    return status == InvitationStatus.PENDING && now.isBefore(expiresAt);
  }

  /**
   * Refuses an invitation that is no longer usable, then an account that was not invited.
   *
   * @param email the address of the caller's account, if it has one
   */
  public void checkAcceptableBy(@Nullable String email, boolean emailVerified, Instant now) {
    if (!usable(now)) {
      throw new InvitationNotValidException();
    }
    if (!emailVerified
        || email == null
        || !email.toLowerCase(Locale.ROOT).equals(this.email.value())) {
      throw new WrongAccountException();
    }
  }
}
