package dev.homestock.households.application.port.in;

import dev.homestock.households.domain.model.Household;
import dev.homestock.households.domain.model.HouseholdChange;
import dev.homestock.households.domain.model.HouseholdDetails;
import dev.homestock.households.domain.model.HouseholdOverview;
import java.util.List;
import java.util.UUID;

/** What a person can do with households. The first argument is always the person who asks. */
public interface ManageHouseholds {
  /** Creates a household with this person as its owner. */
  Household create(UUID userId, HouseholdDetails details);

  /** The person's households, sorted by name. */
  List<HouseholdOverview> list(UUID userId);

  Household get(UUID userId, UUID householdId);

  /**
   * Changes the given details, if the user may and the household still has the given version. A
   * change that changes nothing keeps the version.
   */
  Household change(UUID userId, UUID householdId, long version, HouseholdChange change);
}
