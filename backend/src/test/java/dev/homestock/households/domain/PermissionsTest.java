package dev.homestock.households.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Spec 2.3, the rows for viewing a household and changing its details. */
class PermissionsTest {
  @ParameterizedTest(name = "{0} may {1}: {2}")
  @CsvSource({
    "VIEWER, VIEW, true",
    "MEMBER, VIEW, true",
    "ADMIN,  VIEW, true",
    "OWNER,  VIEW, true",
    "VIEWER, CHANGE_DETAILS, false",
    "MEMBER, CHANGE_DETAILS, false",
    "ADMIN,  CHANGE_DETAILS, true",
    "OWNER,  CHANGE_DETAILS, true",
  })
  void followsTheSpec(Role role, Action action, boolean allowed) {
    assertThat(Permissions.allows(role, action)).isEqualTo(allowed);
  }
}
