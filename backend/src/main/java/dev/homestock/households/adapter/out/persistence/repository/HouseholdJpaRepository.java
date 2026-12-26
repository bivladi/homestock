package dev.homestock.households.adapter.out.persistence.repository;

import dev.homestock.households.adapter.out.persistence.entity.HouseholdEntity;
import dev.homestock.households.domain.model.Household;
import dev.homestock.households.domain.model.HouseholdSummary;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface HouseholdJpaRepository extends JpaRepository<HouseholdEntity, UUID> {
  @Query(
      """
      select new dev.homestock.households.domain.model.HouseholdSummary(h.id, h.name, m.role)
      from HouseholdEntity h join MembershipEntity m on m.id.householdId = h.id
      where m.id.userId = :userId
      order by lower(h.name), h.id
      """)
  List<HouseholdSummary> listFor(UUID userId);

  @Query(
      """
      select new dev.homestock.households.domain.model.Household(
        h.id, h.name, h.timezone, h.currency, h.version, m.role)
      from HouseholdEntity h join MembershipEntity m on m.id.householdId = h.id
      where m.id.userId = :userId and h.id = :householdId
      """)
  Optional<Household> findFor(UUID userId, UUID householdId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<HouseholdEntity> findLockedById(UUID id);
}
