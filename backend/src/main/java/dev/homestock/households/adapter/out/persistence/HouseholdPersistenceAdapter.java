package dev.homestock.households.adapter.out.persistence;

import dev.homestock.households.adapter.out.persistence.entity.HouseholdEntity;
import dev.homestock.households.adapter.out.persistence.repository.HouseholdJpaRepository;
import dev.homestock.households.application.port.out.HouseholdStore;
import dev.homestock.households.domain.model.Household;
import dev.homestock.households.domain.model.HouseholdDetails;
import dev.homestock.households.domain.model.HouseholdSummary;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
class HouseholdPersistenceAdapter implements HouseholdStore {
  private final HouseholdJpaRepository households;

  HouseholdPersistenceAdapter(HouseholdJpaRepository households) {
    this.households = households;
  }

  @Override
  public UUID create(HouseholdDetails details) {
    return households.save(new HouseholdEntity(details)).id();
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
  public void remove(UUID householdId) {
    households.deleteById(householdId);
  }
}
