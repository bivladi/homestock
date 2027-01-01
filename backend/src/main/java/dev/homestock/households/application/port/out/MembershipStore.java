package dev.homestock.households.application.port.out;

import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.model.EmailAddress;
import dev.homestock.households.domain.model.Member;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Keeps who belongs to a household. Every call needs a running transaction, and a change needs the
 * household locked first ({@link HouseholdStore#lock}), unless the household is new.
 */
public interface MembershipStore {
  void add(UUID householdId, UUID userId, Role role);

  /** The members, OWNERs first, then ADMINs, MEMBERs and VIEWERs, each sorted by name. */
  List<Member> members(UUID householdId);

  Optional<Role> roleOf(UUID householdId, UUID userId);

  boolean hasMemberWithEmail(UUID householdId, EmailAddress email);

  long owners(UUID householdId);

  void changeRole(UUID householdId, UUID userId, Role role);

  void remove(UUID householdId, UUID userId);

  /** For deleting the household. */
  void removeAll(UUID householdId);
}
