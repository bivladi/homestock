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
