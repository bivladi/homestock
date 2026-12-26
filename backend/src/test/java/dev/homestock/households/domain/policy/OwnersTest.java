package dev.homestock.households.domain.policy;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.exception.LastOwnerException;
import org.junit.jupiter.api.Test;

/** "A household always keeps at least one OWNER." */
class OwnersTest {
  @Test
  void lastOwnerCannotLeave() {
    assertThatThrownBy(() -> Owners.requireOneLeft(1, Role.OWNER, null))
        .isInstanceOf(LastOwnerException.class);
  }

  @Test
  void lastOwnerCannotBeDemoted() {
    assertThatThrownBy(() -> Owners.requireOneLeft(1, Role.OWNER, Role.ADMIN))
        .isInstanceOf(LastOwnerException.class);
  }

  @Test
  void oneOfTwoOwnersCanLeave() {
    assertThatCode(() -> Owners.requireOneLeft(2, Role.OWNER, null)).doesNotThrowAnyException();
  }

  @Test
  void lastOwnerKeepingOwnerIsFine() {
    assertThatCode(() -> Owners.requireOneLeft(1, Role.OWNER, Role.OWNER))
        .doesNotThrowAnyException();
  }

  @Test
  void othersAreNotCounted() {
    assertThatCode(() -> Owners.requireOneLeft(1, Role.ADMIN, null)).doesNotThrowAnyException();
  }
}
