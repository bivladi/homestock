package dev.homestock.text;

import java.text.BreakIterator;
import java.util.Locale;

/** Text as people see it. The names of households, items and places follow the same rules. */
public final class VisibleText {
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
