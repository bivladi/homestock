package dev.homestock.households.domain.policy;

import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.exception.LastOwnerException;
import org.jspecify.annotations.Nullable;

/** "A household always keeps at least one OWNER": spec 2.3. */
public final class Owners {
  private Owners() {}

  /**
   * Refuses a change that would leave no OWNER.
   *
   * @param ownersBefore the household's OWNERs before the change
   * @param targetBefore the role of the member who changes, leaves or is removed
   * @param targetAfter their new role, or null when they leave or are removed
   */
  public static void requireOneLeft(
      long ownersBefore, Role targetBefore, @Nullable Role targetAfter) {
    var losesAnOwner = targetBefore == Role.OWNER && targetAfter != Role.OWNER;
    if (losesAnOwner && ownersBefore <= 1) {
      throw new LastOwnerException();
    }
  }
}
