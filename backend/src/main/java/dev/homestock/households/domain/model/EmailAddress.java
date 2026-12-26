package dev.homestock.households.domain.model;

import dev.homestock.households.domain.exception.InvalidInvitationException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * An address to invite, in lower case, so that one address is never written in two ways.
 *
 * @param value 3 to 254 characters. Only a shape that a mail server may accept: no quoted forms.
 */
public record EmailAddress(String value) {
  private static final int MAX_LENGTH = 254;

  /** Text without spaces, control characters, dots or what would need quotes in an address. */
  private static final String PART = "[^\\s\\p{Z}\\p{C}.@<>()\\[\\],;:\\\\\"]+";

  /** Letters of any language. The mail library refuses anything else in a domain. */
  private static final String LABEL = "[\\p{L}\\p{N}-]+";

  private static final Pattern SHAPE =
      Pattern.compile(PART + "(\\." + PART + ")*@" + LABEL + "(\\." + LABEL + ")+");

  private static final Pattern SPACES_AROUND = Pattern.compile("^ +| +$");

  public EmailAddress {
    value = SPACES_AROUND.matcher(value).replaceAll("").toLowerCase(Locale.ROOT);
    // The length first, so that a huge text is never matched.
    if (value.length() > MAX_LENGTH || !SHAPE.matcher(value).matches()) {
      throw new InvalidInvitationException("email", "This is not a valid email address.");
    }
  }
}
