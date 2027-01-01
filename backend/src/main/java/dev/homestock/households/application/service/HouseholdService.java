package dev.homestock.households.application.service;

import dev.homestock.households.application.port.in.ManageHouseholds;
import dev.homestock.households.application.port.in.command.ChangeHousehold;
import dev.homestock.households.application.port.in.command.CreateHousehold;
import dev.homestock.households.application.port.in.view.HouseholdSummaryView;
import dev.homestock.households.application.port.in.view.HouseholdView;
import dev.homestock.households.application.port.out.HouseholdContents;
import dev.homestock.households.application.port.out.HouseholdStore;
import dev.homestock.households.application.port.out.InvitationStore;
import dev.homestock.households.application.port.out.MembershipStore;
import dev.homestock.households.application.port.out.ToBuyCounts;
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
import java.util.stream.Collectors;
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
  private final InvitationStore invitations;
  private final ToBuyCounts toBuyCounts;
  private final List<HouseholdContents> contents;
  private final HouseholdViews views;

  HouseholdService(
      HouseholdStore households,
      MembershipStore memberships,
      InvitationStore invitations,
      ToBuyCounts toBuyCounts,
      List<HouseholdContents> contents,
      HouseholdViews views) {
    this.households = households;
    this.memberships = memberships;
    this.invitations = invitations;
    this.toBuyCounts = toBuyCounts;
    this.contents = contents;
    this.views = views;
  }

  @Override
  @Transactional
  public HouseholdView create(UUID userId, CreateHousehold household) {
    var details =
        new HouseholdDetails(household.name(), household.timezone(), household.currency());
    var id = households.create(details);
    memberships.add(id, userId, Role.OWNER);
    // Ids only: names are personal data.
    log.info("Household {} created by user {}", id, userId);
    return views.view(
        new Household(id, details.name(), details.timezone(), details.currency(), 0, Role.OWNER));
  }

  @Override
  @Transactional(readOnly = true)
  public List<HouseholdSummaryView> list(UUID userId) {
    var found = households.listFor(userId);
    var toBuy =
        toBuyCounts.toBuy(
            found.stream().map(HouseholdSummary::id).collect(Collectors.toUnmodifiableSet()));
    return found.stream()
        .map(household -> views.summary(household, toBuy.getOrDefault(household.id(), 0)))
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public HouseholdView get(UUID userId, UUID householdId) {
    return views.view(allowed(userId, householdId, Action.VIEW));
  }

  @Override
  @Transactional
  public HouseholdView change(UUID userId, UUID householdId, ChangeHousehold change) {
    var household = allowed(userId, householdId, Action.CHANGE_DETAILS);
    var details =
        new HouseholdChange(change.name(), change.timezone(), change.currency()).applyTo(household);
    if (household.version() != change.version()) {
      throw new VersionConflictException();
    }
    var fields = changedFields(household, details);
    if (fields.isEmpty()) {
      return views.view(household);
    }
    if (!households.update(householdId, change.version(), details)) {
      throw new VersionConflictException();
    }
    // Field names only: the values may be personal data.
    log.info("Household {} changed by user {}: {}", householdId, userId, fields);
    return views.view(
        new Household(
            householdId,
            details.name(),
            details.timezone(),
            details.currency(),
            change.version() + 1,
            household.role()));
  }

  @Override
  @Transactional
  public void delete(UUID userId, UUID householdId) {
    // Before reading the role, so that nobody joins, leaves or adds something from here on.
    households.lock(householdId);
    var role = memberships.roleOf(householdId, userId).orElseThrow(HouseholdNotFoundException::new);
    if (!Permissions.allows(role, Action.DELETE)) {
      throw new NotAllowedException(Action.DELETE);
    }
    contents.forEach(module -> module.deleteAll(householdId));
    invitations.removeAll(householdId);
    memberships.removeAll(householdId);
    households.remove(householdId);
    log.info("Household {} deleted by user {}", householdId, userId);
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
