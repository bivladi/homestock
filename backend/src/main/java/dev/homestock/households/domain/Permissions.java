package dev.homestock.households.domain;

/** Who may do what in a household: spec 2.3. The only place these rules are written. */
public final class Permissions {
  private Permissions() {}

  public static boolean allows(Role role, Action action) {
    return switch (action) {
      case VIEW -> true;
      case CHANGE_DETAILS -> role == Role.ADMIN || role == Role.OWNER;
    };
  }
}
