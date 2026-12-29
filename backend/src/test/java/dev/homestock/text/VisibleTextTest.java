package dev.homestock.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class VisibleTextTest {
  @Test
  void stripsWhatNobodySeesAtBothEnds() {
    assertThat(VisibleText.strip("\u200b Oat  Milk\u00a0")).isEqualTo("Oat  Milk");
    assertThat(VisibleText.strip(" \u3000\u200b")).isEmpty();
  }

  @Test
  void writesWhatLooksTheSameInOneWay() {
    assertThat(VisibleText.tidy(" Cafe\u0301 \u00a0 au\u200b lait "))
        .isEqualTo("Caf\u00e9 au lait");
    // These are made of parts that nobody sees, and need them.
    for (var name : new String[] {"👨‍👩‍👧 pack", "❤️ tea", "می‌خواهم"}) {
      assertThat(VisibleText.tidy(name)).isEqualTo(name);
    }
    // Not a space: the caller refuses it.
    assertThat(VisibleText.tidy("a\nb")).isEqualTo("a\nb");
  }

  @Test
  void countsCharactersAsPeopleDo() {
    assertThat(VisibleText.length("")).isZero();
    assertThat(VisibleText.length("👨‍👩‍👧❤️")).isEqualTo(2);
  }

  @Test
  void knowsTextOnOneLine() {
    assertThat(VisibleText.isOneLine("a b")).isTrue();
    assertThat(VisibleText.isOneLine("a\nb")).isFalse();
    assertThat(VisibleText.isOneLine("a\u0000")).isFalse();
  }
}
