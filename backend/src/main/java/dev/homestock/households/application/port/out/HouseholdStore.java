package dev.homestock.households.application.port.out;

import dev.homestock.households.domain.model.Household;
import dev.homestock.households.domain.model.HouseholdDetails;
import dev.homestock.households.domain.model.HouseholdSummary;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Keeps households. Every call needs a running transaction. */
public interface HouseholdStore {
  /**
   * Saves a new household with version 0. It has no members yet: the caller adds the owner in the
   * same transaction.
   *
   * @return its id
   */
  UUID create(HouseholdDetails details);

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

  /** Everything that belongs to it must be gone. */
  void remove(UUID householdId);
}
