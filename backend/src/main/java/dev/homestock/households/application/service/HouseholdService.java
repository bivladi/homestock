package dev.homestock.households.application.service;

import dev.homestock.households.application.port.in.ManageHouseholds;
import dev.homestock.households.application.port.out.HouseholdStore;
import dev.homestock.households.application.port.out.MembershipStore;
import dev.homestock.households.domain.enums.Action;
import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.exception.HouseholdNotFoundException;
import dev.homestock.households.domain.exception.NotAllowedException;
import dev.homestock.households.domain.exception.VersionConflictException;
import dev.homestock.households.domain.model.Household;
import dev.homestock.households.domain.model.HouseholdChange;
import dev.homestock.households.domain.model.HouseholdDetails;
import dev.homestock.households.domain.model.HouseholdSummary;
import dev.homestock.households.domain.policy.Permissions;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Household use cases. Every one checks the caller's role with Permissions. */
@Service
class HouseholdService implements ManageHouseholds {
  private static final Logger log = LoggerFactory.getLogger(HouseholdService.class);

  private final HouseholdStore households;
  private final MembershipStore memberships;

  HouseholdService(HouseholdStore households, MembershipStore memberships) {
    this.households = households;
    this.memberships = memberships;
  }

  @Override
  @Transactional
  public Household create(UUID userId, HouseholdDetails details) {
    var id = households.create(details);
    memberships.add(id, userId, Role.OWNER);
    // Ids only: names are personal data.
    log.info("Household {} created by user {}", id, userId);
    return new Household(id, details.name(), details.timezone(), details.currency(), 0, Role.OWNER);
  }

  @Override
  @Transactional(readOnly = true)
  public List<HouseholdSummary> list(UUID userId) {
    return households.listFor(userId);
  }

  @Override
  @Transactional(readOnly = true)
  public Household get(UUID userId, UUID householdId) {
    return allowed(userId, householdId, Action.VIEW);
  }

  @Override
  @Transactional
  public Household change(UUID userId, UUID householdId, long version, HouseholdChange change) {
    var household = allowed(userId, householdId, Action.CHANGE_DETAILS);
    var details = change.applyTo(household);
    if (household.version() != version) {
      throw new VersionConflictException();
    }
    var fields = changedFields(household, details);
    if (fields.isEmpty()) {
      return household;
    }
    if (!households.update(householdId, version, details)) {
      throw new VersionConflictException();
    }
    // Field names only: the values may be personal data.
    log.info("Household {} changed by user {}: {}", householdId, userId, fields);
    return new Household(
        householdId,
        details.name(),
        details.timezone(),
        details.currency(),
        version + 1,
        household.role());
  }

  private static List<String> changedFields(Household before, HouseholdDetails after) {
    var fields = new ArrayList<String>();
    if (!before.name().equals(after.name())) {
      fields.add("name");
    }
    if (!before.timezone().equals(after.timezone())) {
      fields.add("timezone");
    }
    if (!before.currency().equals(after.currency())) {
      fields.add("currency");
    }
    return fields;
  }

  /** The household, if the user is a member whose role allows the action. */
  private Household allowed(UUID userId, UUID householdId, Action action) {
    var household =
        households.findFor(userId, householdId).orElseThrow(HouseholdNotFoundException::new);
    if (!Permissions.allows(household.role(), action)) {
      throw new NotAllowedException(action);
    }
    return household;
  }
}
