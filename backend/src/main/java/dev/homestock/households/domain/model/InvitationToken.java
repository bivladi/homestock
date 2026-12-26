package dev.homestock.households.domain.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The secret in an invitation link. Whoever has it can see the invitation, so only its hash is
 * stored, and it never goes into a log.
 */
public record InvitationToken(String value) {
  private static final int BYTES = 32;
  private static final Pattern SHAPE = Pattern.compile("[A-Za-z0-9_-]{43}");
  private static final SecureRandom RANDOM = new SecureRandom();

  public InvitationToken {
    if (!SHAPE.matcher(value).matches()) {
      throw new IllegalArgumentException("Not an invitation token");
    }
  }

  public static InvitationToken create() {
    var bytes = new byte[BYTES];
    RANDOM.nextBytes(bytes);
    return new InvitationToken(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
  }

  /** The token, or nothing when the text cannot be one. */
  public static Optional<InvitationToken> parse(String text) {
    return SHAPE.matcher(text).matches()
        ? Optional.of(new InvitationToken(text))
        : Optional.empty();
  }

  /** SHA-256. The token is random and long, so it needs no salt or slow hash. */
  public byte[] hash() {
    try {
      return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("Every Java has SHA-256", e);
    }
  }

  @Override
  public String toString() {
    return "InvitationToken[hidden]";
  }
}
