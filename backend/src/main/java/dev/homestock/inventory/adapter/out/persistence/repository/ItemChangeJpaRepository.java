package dev.homestock.inventory.adapter.out.persistence.repository;

import dev.homestock.inventory.adapter.out.persistence.entity.ItemChangeEntity;
import dev.homestock.inventory.adapter.out.persistence.entity.ItemChangeRow;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ItemChangeJpaRepository extends JpaRepository<ItemChangeEntity, UUID> {
  /** A change with its names. Whoever undid it did so once, so the join adds no rows. */
  String ROWS =
      """
      select new dev.homestock.inventory.adapter.out.persistence.entity.ItemChangeRow(
        c, i.name, i.removedAt, u.displayName, undo.id)
      from ItemChangeEntity c
        join ItemEntity i on i.id = c.itemId
        join ActorEntity u on u.id = c.userId
        left join ItemChangeEntity undo on undo.undoes = c.id
      where c.householdId = :householdId
      """;

  Optional<ItemChangeEntity> findByHouseholdIdAndIdempotencyKey(
      UUID householdId, UUID idempotencyKey);

  @Query(
      "select c.itemId from ItemChangeEntity c where c.householdId = :householdId and c.id = :id")
  Optional<UUID> itemOf(UUID householdId, UUID id);

  @Query(ROWS + " and c.id = :id")
  Optional<ItemChangeRow> find(UUID householdId, UUID id);

  @Query(ROWS + " and c.idempotencyKey = :key")
  Optional<ItemChangeRow> findByKey(UUID householdId, UUID key);

  /**
   * Newest first. The database makes an id when it stores the change, after the lock of the item is
   * taken, so ids follow the order in which things happened to an item.
   */
  @Query(
      ROWS
          + """
           and (:itemId is null or c.itemId = :itemId) and (:before is null or c.id < :before)
          order by c.id desc
          """)
  List<ItemChangeRow> list(
      UUID householdId, @Nullable UUID itemId, @Nullable UUID before, Limit limit);

  @Modifying
  @Query("delete from ItemChangeEntity e where e.householdId = :householdId")
  void deleteAllOf(UUID householdId);
}
