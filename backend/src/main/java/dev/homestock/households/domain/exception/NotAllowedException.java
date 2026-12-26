package dev.homestock.households.domain.exception;

import dev.homestock.households.domain.enums.Action;
import dev.homestock.households.domain.enums.Role;
import java.util.Locale;

/** The caller is a member, but their role does not allow the action. */
public final class NotAllowedException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public NotAllowedException(Action action) {
    this(action.description());
  }

  private NotAllowedException(String what) {
    super("Your role does not allow " + what + ".");
  }

  /** Changing the role of, or removing, a member with this role: Permissions.mayManage. */
  public static NotAllowedException toManage(Role target) {
    return new NotAllowedException("changing or removing " + plural(target));
  }

  /** Giving this role: Permissions.mayAssign. */
  public static NotAllowedException toAssign(Role role) {
    return new NotAllowedException("making someone " + article(role) + " " + name(role));
  }

  /** Revoking or replacing an invitation with this role: Permissions.mayAssign. */
  public static NotAllowedException toRevokeInvitationAs(Role role) {
    return new NotAllowedException("revoking an invitation as " + name(role));
  }

  private static String name(Role role) {
    return role.name().toLowerCase(Locale.ROOT);
  }

  private static String plural(Role role) {
    return name(role) + "s";
  }

  private static String article(Role role) {
    return role == Role.ADMIN || role == Role.OWNER ? "an" : "a";
  }
}
