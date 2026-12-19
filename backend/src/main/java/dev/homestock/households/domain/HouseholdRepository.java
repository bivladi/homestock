package dev.homestock.households.domain;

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
}
