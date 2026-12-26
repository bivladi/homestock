package dev.homestock.households.application.port.out;

import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.model.Household;
import dev.homestock.households.domain.model.HouseholdDetails;
import dev.homestock.households.domain.model.HouseholdSummary;
import dev.homestock.households.domain.model.Member;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HouseholdRepository {
  /** Saves a new household with the given user as its owner. */
  Household create(HouseholdDetails details, UUID ownerId);

  /** The user's households, sorted by name. */
  List<HouseholdSummary> listFor(UUID userId);

  /** The household with the user's role, or nothing when the user is not a member. */
  Optional<Household> findFor(UUID userId, UUID householdId);

  /**
   * Saves new details if the household still has the given version, and counts the version up.
   *
   * @return false when the version has changed in the meantime
   */
  boolean update(UUID householdId, long version, HouseholdDetails details);

  /**
   * Locks the household row until the transaction ends. Every membership change calls this first,
   * so two changes to one household's members never overlap.
   *
   * @return false when there is no such household
   */
  boolean lock(UUID householdId);

  /** The members, OWNERs first, then ADMINs, MEMBERs and VIEWERs, each sorted by name. */
  List<Member> members(UUID householdId);

  Optional<Role> roleOf(UUID householdId, UUID userId);

  long owners(UUID householdId);

  void changeRole(UUID householdId, UUID userId, Role role);

  void remove(UUID householdId, UUID userId);
}
