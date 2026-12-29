package dev.homestock.text;

import java.text.BreakIterator;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Text as people see it. The names of households, items and places follow the same rules. */
public final class VisibleText {
  /** Zero-width space, word joiner, byte order mark and soft hyphen. */
  private static final Pattern ZERO_WIDTH = Pattern.compile("[\\u200B\\u2060\\uFEFF\\u00AD]");

  /** Spaces of every width. Not tabs and line breaks: those are control characters. */
  private static final Pattern SPACES = Pattern.compile("\\p{Z}+");

  private VisibleText() {}

  /** Removes spaces at both ends, including non-breaking and zero-width ones. */
  public static String strip(String text) {
    var start = 0;
    var end = text.length();
    while (start < end && isInvisible(text.codePointAt(start))) {
      start += Character.charCount(text.codePointAt(start));
    }
    while (end > start && isInvisible(text.codePointBefore(end))) {
      end -= Character.charCount(text.codePointBefore(end));
    }
    return text.substring(start, end);
  }

  /**
   * One way to write names that look the same: stripped, with one plain space for each run of
   * spaces, without zero-width spaces, and with "é" as one character. Joiners inside stay, because
   * emoji such as 👨‍👩‍👧 and some languages need them.
   */
  public static String tidy(String text) {
    var composed = Normalizer.normalize(text, Normalizer.Form.NFC);
    var visible = ZERO_WIDTH.matcher(composed).replaceAll("");
    return strip(SPACES.matcher(visible).replaceAll(" "));
  }

  /** Characters as people see them: 👨‍👩‍👧 and ❤️ count as one each, though made of several. */
  public static int length(String text) {
    var characters = BreakIterator.getCharacterInstance(Locale.ROOT);
    characters.setText(text);
    var count = 0;
    while (characters.next() != BreakIterator.DONE) {
      count++;
    }
    return count;
  }

  /** Whether the text has no line breaks, tabs or other control characters. */
  public static boolean isOneLine(String text) {
    return text.codePoints().noneMatch(c -> Character.getType(c) == Character.CONTROL);
  }

  private static boolean isInvisible(int c) {
    return Character.isWhitespace(c)
        || Character.isSpaceChar(c)
        || Character.getType(c) == Character.FORMAT;
  }
}
