package dev.homestock.inventory.adapter.out.persistence.repository;

import dev.homestock.inventory.adapter.out.persistence.entity.ItemEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ItemJpaRepository extends JpaRepository<ItemEntity, UUID> {
  /** Loads the places in the same query, not with one more for each item. */
  @Query(
      """
      select i from ItemEntity i left join fetch i.placeIds
      where i.householdId = :householdId and i.removedAt is null
      order by lower(i.name)
      """)
  List<ItemEntity> listOf(UUID householdId);

  Optional<ItemEntity> findByHouseholdIdAndIdAndRemovedAtIsNull(UUID householdId, UUID id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<ItemEntity> findLockedByHouseholdIdAndIdAndRemovedAtIsNull(UUID householdId, UUID id);

  /** The database changes the case on both sides, so it agrees with the unique index. */
  @Query(
      """
      select i.id from ItemEntity i
      where i.householdId = :householdId and i.removedAt is null and lower(i.name) = lower(:name)
      """)
  Optional<UUID> findIdByName(UUID householdId, String name);

  long countByHouseholdIdAndRemovedAtIsNull(UUID householdId);

  /** How many items each place has. Places without items are left out. */
  @Query(
      """
      select p as placeId, count(i) as items from ItemEntity i join i.placeIds p
      where i.householdId = :householdId and i.removedAt is null
      group by p
      """)
  List<PlaceCount> countByPlace(UUID householdId);

  interface PlaceCount {
    UUID getPlaceId();

    long getItems();
  }

  /** Also removed items. Always in the same order, so that two who lock several cannot deadlock. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  List<ItemEntity> findAllLockedByHouseholdIdOrderById(UUID householdId);

  @Modifying
  @Query("delete from ItemEntity e where e.householdId = :householdId")
  void deleteAllOf(UUID householdId);
}
