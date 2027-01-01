package dev.homestock.households.domain.policy;

import dev.homestock.households.domain.enums.Action;
import dev.homestock.households.domain.enums.Role;

/**
 * Who may do what in a household: phase 0, spec 2.3, and phase 1, spec 2.6. The only place these
 * rules are written.
 */
public final class Permissions {
  private Permissions() {}

  public static boolean allows(Role role, Action action) {
    return switch (action) {
      case VIEW, LEAVE -> true;
      case CHANGE_DETAILS, MANAGE_INVITATIONS -> role == Role.ADMIN || role == Role.OWNER;
      case CHANGE_ITEMS, CHANGE_AMOUNTS -> role != Role.VIEWER;
      case DELETE -> role == Role.OWNER;
    };
  }

  /** Whether the actor may give this role, by inviting someone or by changing a member's role. */
  public static boolean mayAssign(Role actor, Role role) {
    return switch (actor) {
      case OWNER -> true;
      case ADMIN -> role == Role.MEMBER || role == Role.VIEWER;
      case MEMBER, VIEWER -> false;
    };
  }

  /** Whether the actor may change the role of, or remove, a member who has the target role. */
  public static boolean mayManage(Role actor, Role target) {
    return switch (actor) {
      case OWNER -> true;
      case ADMIN -> target == Role.MEMBER || target == Role.VIEWER;
      case MEMBER, VIEWER -> false;
    };
  }
}
