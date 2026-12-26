package dev.homestock.households.adapter.out.persistence;

import dev.homestock.households.adapter.out.persistence.entity.HouseholdEntity;
import dev.homestock.households.adapter.out.persistence.entity.MembershipEntity;
import dev.homestock.households.adapter.out.persistence.entity.MembershipId;
import dev.homestock.households.adapter.out.persistence.repository.HouseholdJpaRepository;
import dev.homestock.households.adapter.out.persistence.repository.MembershipJpaRepository;
import dev.homestock.households.application.port.out.HouseholdRepository;
import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.model.Household;
import dev.homestock.households.domain.model.HouseholdDetails;
import dev.homestock.households.domain.model.HouseholdSummary;
import dev.homestock.households.domain.model.Member;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;

@Repository
class JpaHouseholdRepository implements HouseholdRepository {
  private final HouseholdJpaRepository households;
  private final MembershipJpaRepository memberships;

  JpaHouseholdRepository(HouseholdJpaRepository households, MembershipJpaRepository memberships) {
    this.households = households;
    this.memberships = memberships;
  }

  @Override
  public Household create(HouseholdDetails details, UUID ownerId) {
    var household = households.save(new HouseholdEntity(details));
    memberships.save(new MembershipEntity(new MembershipId(household.id(), ownerId), Role.OWNER));
    return new Household(
        household.id(),
        details.name(),
        details.timezone(),
        details.currency(),
        household.version(),
        Role.OWNER);
  }

  @Override
  public List<HouseholdSummary> listFor(UUID userId) {
    return households.listFor(userId);
  }

  @Override
  public Optional<Household> findFor(UUID userId, UUID householdId) {
    return households.findFor(userId, householdId);
  }

  @Override
  public boolean update(UUID householdId, long version, HouseholdDetails details) {
    var household = households.findById(householdId).orElse(null);
    if (household == null || household.version() != version) {
      return false;
    }
    household.change(details);
    try {
      // Written now rather than at the end of the transaction, to learn of a change in between.
      households.flush();
      return true;
    } catch (OptimisticLockingFailureException e) {
      return false;
    }
  }

  @Override
  public boolean lock(UUID householdId) {
    return households.findLockedById(householdId).isPresent();
  }

  @Override
  public List<Member> members(UUID householdId) {
    return memberships.members(householdId);
  }

  @Override
  public Optional<Role> roleOf(UUID householdId, UUID userId) {
    return memberships.findById(new MembershipId(householdId, userId)).map(MembershipEntity::role);
  }

  @Override
  public long owners(UUID householdId) {
    return memberships.countByIdHouseholdIdAndRole(householdId, Role.OWNER);
  }

  @Override
  public void changeRole(UUID householdId, UUID userId, Role role) {
    memberships
        .findById(new MembershipId(householdId, userId))
        .ifPresent(membership -> membership.changeRole(role));
  }

  @Override
  public void remove(UUID householdId, UUID userId) {
    memberships.deleteById(new MembershipId(householdId, userId));
  }
}
