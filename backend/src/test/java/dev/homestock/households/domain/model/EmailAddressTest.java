package dev.homestock.households.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.households.domain.exception.InvalidInvitationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EmailAddressTest {
  @Test
  void normalises() {
    assertThat(new EmailAddress(" Kim@Example.com ").value()).isEqualTo("kim@example.com");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "a@b.c",
        "kim.lee+home@mail.example.co.uk",
        "o'neil@example.com",
        "jürgen@bücher.de"
      })
  void accepts(String address) {
    assertThat(new EmailAddress(address).value()).isEqualTo(address);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "kim",
        "kim@",
        "@example.com",
        "kim@@example.com",
        "kim@localhost",
        "k im@example.com",
        "k\u00a0im@example.com",
        "kim@example.com\n",
        "kim\u0000@example.com",
        // A mail server would refuse these every time.
        "kim@example.",
        "kim@.com",
        "kim@exam_ple.com",
        "kim@example.com!",
        "kim..lee@example.com",
        "kim,ben@example.com",
        "<kim@example.com>",
      })
  void refuses(String address) {
    assertRefused(address);
  }

  @Test
  void refusesMoreThan254Characters() {
    var end = "@example.com";
    assertThat(new EmailAddress("k".repeat(254 - end.length()) + end).value()).hasSize(254);
    assertRefused("k".repeat(255 - end.length()) + end);
  }

  private static void assertRefused(String address) {
    assertThatThrownBy(() -> new EmailAddress(address))
        .isInstanceOfSatisfying(
            InvalidInvitationException.class, e -> assertThat(e.field()).isEqualTo("email"));
  }
}
