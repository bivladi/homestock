package dev.homestock.inventory.adapter.out.persistence.repository;

import dev.homestock.inventory.adapter.out.persistence.entity.PlaceEntity;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PlaceJpaRepository extends JpaRepository<PlaceEntity, UUID> {
  @Query("select p from PlaceEntity p where p.householdId = :householdId order by lower(p.name)")
  List<PlaceEntity> listOf(UUID householdId);

  Optional<PlaceEntity> findByHouseholdIdAndId(UUID householdId, UUID id);

  Optional<PlaceEntity> findByHouseholdIdAndIdempotencyKey(UUID householdId, UUID idempotencyKey);

  /** The database changes the case on both sides, so it agrees with the unique index. */
  @Query(
      """
      select p from PlaceEntity p
      where p.householdId = :householdId and lower(p.name) = lower(:name)
      """)
  Optional<PlaceEntity> findByName(UUID householdId, String name);

  long countByHouseholdIdAndIdIn(UUID householdId, Set<UUID> ids);

  long countByHouseholdId(UUID householdId);

  @Modifying
  @Query("delete from PlaceEntity e where e.householdId = :householdId")
  void deleteAllOf(UUID householdId);
}
