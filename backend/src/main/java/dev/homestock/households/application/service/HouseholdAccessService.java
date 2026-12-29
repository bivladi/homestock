package dev.homestock.households.application.service;

import dev.homestock.households.application.port.in.HouseholdAccess;
import dev.homestock.households.application.port.out.HouseholdStore;
import dev.homestock.households.application.port.out.MembershipStore;
import dev.homestock.households.domain.enums.Action;
import dev.homestock.households.domain.exception.HouseholdNotFoundException;
import dev.homestock.households.domain.exception.NotAllowedException;
import dev.homestock.households.domain.policy.Permissions;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs in the transaction of the module that asks, so that the lock lasts as long as its change.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
class HouseholdAccessService implements HouseholdAccess {
  private final HouseholdStore households;
  private final MembershipStore memberships;

  HouseholdAccessService(HouseholdStore households, MembershipStore memberships) {
    this.households = households;
    this.memberships = memberships;
  }

  @Override
  public void requireMember(UUID userId, UUID householdId) {
    require(userId, householdId, Action.VIEW);
  }

  @Override
  public void requireMayChangeItems(UUID userId, UUID householdId) {
    if (!households.lock(householdId)) {
      throw new HouseholdNotFoundException();
    }
    require(userId, householdId, Action.CHANGE_ITEMS);
  }

  @Override
  public void requireMayChangeAmounts(UUID userId, UUID householdId) {
    require(userId, householdId, Action.CHANGE_AMOUNTS);
  }

  private void require(UUID userId, UUID householdId, Action action) {
    var role = memberships.roleOf(householdId, userId).orElseThrow(HouseholdNotFoundException::new);
    if (!Permissions.allows(role, action)) {
      throw new NotAllowedException(action);
    }
  }
}
