package dev.homestock.households.application.service;

import dev.homestock.households.application.port.in.ManageMembers;
import dev.homestock.households.application.port.in.view.MemberView;
import dev.homestock.households.application.port.out.HouseholdStore;
import dev.homestock.households.application.port.out.MembershipStore;
import dev.homestock.households.domain.enums.Action;
import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.exception.HouseholdNotFoundException;
import dev.homestock.households.domain.exception.MemberNotFoundException;
import dev.homestock.households.domain.exception.NotAllowedException;
import dev.homestock.households.domain.policy.Owners;
import dev.homestock.households.domain.policy.Permissions;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Who belongs to a household. Every change locks the household row first and reads the roles under
 * that lock, so two changes at once cannot leave the household without an OWNER (spec 3.2).
 */
@Service
class MemberService implements ManageMembers {
  private static final Logger log = LoggerFactory.getLogger(MemberService.class);

  private final HouseholdStore households;
  private final MembershipStore memberships;
  private final MemberViews views;

  MemberService(HouseholdStore households, MembershipStore memberships, MemberViews views) {
    this.households = households;
    this.memberships = memberships;
    this.views = views;
  }

  @Override
  @Transactional(readOnly = true)
  public List<MemberView> list(UUID userId, UUID householdId) {
    var role = memberships.roleOf(householdId, userId).orElseThrow(HouseholdNotFoundException::new);
    if (!Permissions.allows(role, Action.VIEW)) {
      throw new NotAllowedException(Action.VIEW);
    }
    return views.views(memberships.members(householdId));
  }

  @Override
  @Transactional
  public MemberView changeRole(UUID userId, UUID householdId, UUID memberId, Role role) {
    var actor = lockAndGetRole(householdId, userId);
    var target = targetRole(householdId, memberId);
    if (!Permissions.mayManage(actor, target)) {
      throw NotAllowedException.toManage(target);
    }
    if (!Permissions.mayAssign(actor, role)) {
      throw NotAllowedException.toAssign(role);
    }
    Owners.requireOneLeft(memberships.owners(householdId), target, role);
    if (target != role) {
      memberships.changeRole(householdId, memberId, role);
      log.info(
          "Member {} of household {} given role {} by user {}",
          memberId,
          householdId,
          role,
          userId);
    }
    return memberships.members(householdId).stream()
        .filter(member -> member.userId().equals(memberId))
        .findFirst()
        .map(views::view)
        .orElseThrow(MemberNotFoundException::new);
  }

  @Override
  @Transactional
  public void remove(UUID userId, UUID householdId, UUID memberId) {
    var actor = lockAndGetRole(householdId, userId);
    var leaving = userId.equals(memberId);
    var target = leaving ? actor : targetRole(householdId, memberId);
    if (leaving && !Permissions.allows(actor, Action.LEAVE)) {
      throw new NotAllowedException(Action.LEAVE);
    }
    if (!leaving && !Permissions.mayManage(actor, target)) {
      throw NotAllowedException.toManage(target);
    }
    Owners.requireOneLeft(memberships.owners(householdId), target, null);
    memberships.remove(householdId, memberId);
    if (leaving) {
      log.info("Member {} left household {}", memberId, householdId);
    } else {
      log.info("Member {} removed from household {} by user {}", memberId, householdId, userId);
    }
  }

  /** Locks the household and returns the caller's role, or 404 for a non-member. */
  private Role lockAndGetRole(UUID householdId, UUID userId) {
    if (!households.lock(householdId)) {
      throw new HouseholdNotFoundException();
    }
    return memberships.roleOf(householdId, userId).orElseThrow(HouseholdNotFoundException::new);
  }

  private Role targetRole(UUID householdId, UUID memberId) {
    return memberships.roleOf(householdId, memberId).orElseThrow(MemberNotFoundException::new);
  }
}
