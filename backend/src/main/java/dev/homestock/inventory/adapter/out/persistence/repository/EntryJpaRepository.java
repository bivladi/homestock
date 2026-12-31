package dev.homestock.inventory.adapter.out.persistence.repository;

import dev.homestock.inventory.adapter.out.persistence.entity.EntryEntity;
import dev.homestock.inventory.adapter.out.persistence.entity.EntryRow;
import dev.homestock.inventory.adapter.out.persistence.entity.ToBuyCount;
import dev.homestock.inventory.application.port.out.EntryStore;
import dev.homestock.inventory.domain.enums.EntryStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface EntryJpaRepository extends JpaRepository<EntryEntity, UUID> {
  /** An entry with its names. It is finished by one change at most that nobody has undone. */
  String ROWS =
      """
      select new dev.homestock.inventory.adapter.out.persistence.entity.EntryRow(
        e, adder.displayName, orderer.displayName, c.id)
      from EntryEntity e
        left join ActorEntity adder on adder.id = e.addedBy
        left join ActorEntity orderer on orderer.id = e.orderedBy
        left join ItemChangeEntity c on c.entryId = e.id
          and not exists (select 1 from ItemChangeEntity undo where undo.undoes = c.id)
      where e.householdId = :householdId
      """;

  @Query(ROWS + " and e.status <> DONE and (:status is null or e.status = :status) order by e.id")
  List<EntryRow> list(UUID householdId, @Nullable EntryStatus status);

  @Query(ROWS + " and e.id = :id")
  Optional<EntryRow> find(UUID householdId, UUID id);

  @Query(
      """
      select e.id from EntryEntity e
      where e.householdId = :householdId and e.idempotencyKey = :key
      """)
  Optional<UUID> findIdByKey(UUID householdId, UUID key);

  @Query(
      """
      select new dev.homestock.inventory.application.port.out.EntryStore$Subject(e.itemId)
      from EntryEntity e where e.householdId = :householdId and e.id = :id
      """)
  Optional<EntryStore.Subject> subjectOf(UUID householdId, UUID id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<EntryEntity> findLockedByHouseholdIdAndId(UUID householdId, UUID id);

  @Query(
      """
      select e from EntryEntity e
      where e.householdId = :householdId and e.itemId = :itemId and e.status <> DONE
      """)
  Optional<EntryEntity> findOpen(UUID householdId, UUID itemId);

  @Query(
      """
      select count(e) from EntryEntity e
      where e.householdId = :householdId and e.status <> DONE and e.addedBy is not null
      """)
  long countAddedByPeople(UUID householdId);

  @Query(
      """
      select new dev.homestock.inventory.adapter.out.persistence.entity.ToBuyCount(
        e.householdId, count(e))
      from EntryEntity e
      where e.householdId in :householdIds and e.status = TO_BUY
      group by e.householdId
      """)
  List<ToBuyCount> countToBuy(Set<UUID> householdIds);

  @Modifying
  @Query("delete from EntryEntity e where e.householdId = :householdId")
  void deleteAllOf(UUID householdId);
}
