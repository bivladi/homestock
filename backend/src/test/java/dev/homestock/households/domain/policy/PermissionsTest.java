package dev.homestock.households.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.homestock.households.domain.enums.Action;
import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.exception.NotAllowedException;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Every cell of the permission tables: phase 0, spec 2.3, and phase 1, spec 2.6. */
class PermissionsTest {
  @ParameterizedTest(name = "{0} may {1}: {2}")
  @CsvSource({
    "VIEWER, VIEW, true",
    "MEMBER, VIEW, true",
    "ADMIN,  VIEW, true",
    "OWNER,  VIEW, true",
    "VIEWER, LEAVE, true",
    "MEMBER, LEAVE, true",
    "ADMIN,  LEAVE, true",
    "OWNER,  LEAVE, true",
    "VIEWER, CHANGE_DETAILS, false",
    "MEMBER, CHANGE_DETAILS, false",
    "ADMIN,  CHANGE_DETAILS, true",
    "OWNER,  CHANGE_DETAILS, true",
    "VIEWER, MANAGE_INVITATIONS, false",
    "MEMBER, MANAGE_INVITATIONS, false",
    "ADMIN,  MANAGE_INVITATIONS, true",
    "OWNER,  MANAGE_INVITATIONS, true",
    "VIEWER, CHANGE_ITEMS, false",
    "MEMBER, CHANGE_ITEMS, true",
    "ADMIN,  CHANGE_ITEMS, true",
    "OWNER,  CHANGE_ITEMS, true",
    "VIEWER, CHANGE_AMOUNTS, false",
    "MEMBER, CHANGE_AMOUNTS, true",
    "ADMIN,  CHANGE_AMOUNTS, true",
    "OWNER,  CHANGE_AMOUNTS, true",
    "VIEWER, DELETE, false",
    "MEMBER, DELETE, false",
    "ADMIN,  DELETE, false",
    "OWNER,  DELETE, true",
  })
  void allowsActionsAsTheSpecSays(Role role, Action action, boolean allowed) {
    assertThat(Permissions.allows(role, action)).isEqualTo(allowed);
  }

  /** Inviting as a role and giving a role: "Invite as …" and "An ADMIN can assign only …". */
  @ParameterizedTest(name = "{0} may give the role {1}: {2}")
  @CsvSource({
    "VIEWER, VIEWER, false",
    "VIEWER, MEMBER, false",
    "VIEWER, ADMIN,  false",
    "VIEWER, OWNER,  false",
    "MEMBER, VIEWER, false",
    "MEMBER, MEMBER, false",
    "MEMBER, ADMIN,  false",
    "MEMBER, OWNER,  false",
    "ADMIN,  VIEWER, true",
    "ADMIN,  MEMBER, true",
    "ADMIN,  ADMIN,  false",
    "ADMIN,  OWNER,  false",
    "OWNER,  VIEWER, true",
    "OWNER,  MEMBER, true",
    "OWNER,  ADMIN,  true",
    "OWNER,  OWNER,  true",
  })
  void assignsRolesAsTheSpecSays(Role actor, Role role, boolean allowed) {
    assertThat(Permissions.mayAssign(actor, role)).isEqualTo(allowed);
  }

  /** "Change role or remove: MEMBER, VIEWER" and "…: ADMIN, OWNER". */
  @ParameterizedTest(name = "{0} may manage a {1}: {2}")
  @CsvSource({
    "VIEWER, VIEWER, false",
    "VIEWER, MEMBER, false",
    "VIEWER, ADMIN,  false",
    "VIEWER, OWNER,  false",
    "MEMBER, VIEWER, false",
    "MEMBER, MEMBER, false",
    "MEMBER, ADMIN,  false",
    "MEMBER, OWNER,  false",
    "ADMIN,  VIEWER, true",
    "ADMIN,  MEMBER, true",
    "ADMIN,  ADMIN,  false",
    "ADMIN,  OWNER,  false",
    "OWNER,  VIEWER, true",
    "OWNER,  MEMBER, true",
    "OWNER,  ADMIN,  true",
    "OWNER,  OWNER,  true",
  })
  void managesMembersAsTheSpecSays(Role actor, Role target, boolean allowed) {
    assertThat(Permissions.mayManage(actor, target)).isEqualTo(allowed);
  }

  @Test
  void notAllowedMessageNamesNoEnum() {
    Arrays.stream(Action.values())
        .map(action -> new NotAllowedException(action).getMessage())
        .forEach(message -> assertThat(message).doesNotContain("_").endsWith("."));
  }

  @Test
  void refusalsToManageOrAssignReadNaturally() {
    assertThat(NotAllowedException.toManage(Role.ADMIN).getMessage())
        .isEqualTo("Your role does not allow changing or removing admins.");
    assertThat(NotAllowedException.toAssign(Role.OWNER).getMessage())
        .isEqualTo("Your role does not allow making someone an owner.");
  }
}
