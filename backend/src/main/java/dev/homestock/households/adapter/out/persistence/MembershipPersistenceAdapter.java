package dev.homestock.households.adapter.out.persistence;

import dev.homestock.households.adapter.out.persistence.entity.MembershipEntity;
import dev.homestock.households.adapter.out.persistence.entity.MembershipId;
import dev.homestock.households.adapter.out.persistence.repository.MembershipJpaRepository;
import dev.homestock.households.application.port.out.MembershipStore;
import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.model.EmailAddress;
import dev.homestock.households.domain.model.Member;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
class MembershipPersistenceAdapter implements MembershipStore {
  private final MembershipJpaRepository memberships;

  MembershipPersistenceAdapter(MembershipJpaRepository memberships) {
    this.memberships = memberships;
  }

  @Override
  public void add(UUID householdId, UUID userId, Role role) {
    memberships.save(new MembershipEntity(new MembershipId(householdId, userId), role));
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
  public boolean hasMemberWithEmail(UUID householdId, EmailAddress email) {
    return memberships.hasMemberWithEmail(householdId, email.value());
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

  @Override
  public void removeAll(UUID householdId) {
    memberships.deleteAllOf(householdId);
  }
}
