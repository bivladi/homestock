package dev.homestock.households.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class InvitationTokenTest {
  @Test
  void isRandomAnd43Characters() {
    var values = IntStream.range(0, 100).mapToObj(i -> InvitationToken.create().value()).toList();

    assertThat(values).doesNotHaveDuplicates().allMatch(v -> v.matches("[A-Za-z0-9_-]{43}"));
  }

  @Test
  void parsesWhatItCreates() {
    var token = InvitationToken.create();

    assertThat(InvitationToken.parse(token.value())).contains(token);
  }

  @ParameterizedTest
  @MethodSource
  void refusesOtherShapes(String text) {
    assertThat(InvitationToken.parse(text)).isEmpty();
  }

  static Stream<String> refusesOtherShapes() {
    var a42 = "a".repeat(42);
    return Stream.of("", a42, a42 + "aa", a42 + "+", a42 + "/", a42 + "=", a42 + "a\n");
  }

  @Test
  void hashIsSha256OfTheValue() throws Exception {
    var token = InvitationToken.create();
    var expected =
        MessageDigest.getInstance("SHA-256")
            .digest(token.value().getBytes(StandardCharsets.US_ASCII));

    assertThat(token.hash()).isEqualTo(expected);
  }

  @Test
  void toStringHidesTheValue() {
    var token = InvitationToken.create();

    assertThat(token.toString()).doesNotContain(token.value());
  }
}
