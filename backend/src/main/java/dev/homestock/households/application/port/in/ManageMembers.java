package dev.homestock.households.application.port.in;

import dev.homestock.households.application.port.in.view.MemberView;
import dev.homestock.households.domain.enums.Role;
import java.util.List;
import java.util.UUID;

/** What a person can do with a household's members. The first argument is the person who asks. */
public interface ManageMembers {
  /** The members, OWNERs first, then ADMINs, MEMBERs and VIEWERs, each sorted by name. */
  List<MemberView> list(UUID userId, UUID householdId);

  MemberView changeRole(UUID userId, UUID householdId, UUID memberId, Role role);

  /** Removes a member. Removing yourself means leaving. */
  void remove(UUID userId, UUID householdId, UUID memberId);
}
