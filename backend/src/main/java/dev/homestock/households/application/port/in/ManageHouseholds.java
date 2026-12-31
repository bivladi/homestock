package dev.homestock.households.application.port.in;

import dev.homestock.households.application.port.in.command.ChangeHousehold;
import dev.homestock.households.application.port.in.command.CreateHousehold;
import dev.homestock.households.application.port.in.view.HouseholdSummaryView;
import dev.homestock.households.application.port.in.view.HouseholdView;
import java.util.List;
import java.util.UUID;

/** What a person can do with households. The first argument is always the person who asks. */
public interface ManageHouseholds {
  /** Creates a household with this person as its owner. */
  HouseholdView create(UUID userId, CreateHousehold household);

  /** The person's households, sorted by name. */
  List<HouseholdSummaryView> list(UUID userId);

  HouseholdView get(UUID userId, UUID householdId);

  /**
   * Changes the given details, if the user may and the household still has the version the change
   * is based on. A change that changes nothing keeps the version.
   */
  HouseholdView change(UUID userId, UUID householdId, ChangeHousehold change);

  /**
   * Deletes the household for good, with everything in it, for all its members. Only an OWNER may.
   */
  void delete(UUID userId, UUID householdId);
}
