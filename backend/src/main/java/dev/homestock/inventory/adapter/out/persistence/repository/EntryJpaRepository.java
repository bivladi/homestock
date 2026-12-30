package dev.homestock.inventory.adapter.out.persistence.repository;

import dev.homestock.inventory.adapter.out.persistence.entity.EntryEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EntryJpaRepository extends JpaRepository<EntryEntity, UUID> {
  @Query(
      """
      select e from EntryEntity e
      where e.householdId = :householdId and e.itemId = :itemId and e.status <> DONE
      """)
  Optional<EntryEntity> findOpen(UUID householdId, UUID itemId);
}
