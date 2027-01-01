package dev.homestock.inventory.adapter.out.persistence;

import dev.homestock.inventory.adapter.out.persistence.entity.ItemChangeEntity;
import dev.homestock.inventory.adapter.out.persistence.entity.ItemChangeRow;
import dev.homestock.inventory.adapter.out.persistence.repository.ItemChangeJpaRepository;
import dev.homestock.inventory.application.port.out.ItemChangeStore;
import dev.homestock.inventory.domain.enums.ChangeKind;
import dev.homestock.inventory.domain.model.Effect;
import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ItemChange;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
class ItemChangePersistenceAdapter implements ItemChangeStore {
  private final ItemChangeJpaRepository changes;

  ItemChangePersistenceAdapter(ItemChangeJpaRepository changes) {
    this.changes = changes;
  }

  @Override
  public Optional<UUID> itemAddedWith(UUID householdId, UUID key) {
    return changes
        .findByHouseholdIdAndIdempotencyKey(householdId, key)
        .map(ItemChangeEntity::itemId);
  }

  @Override
  public void added(UUID householdId, Item item, UUID userId, UUID key) {
    changes.save(
        new ItemChangeEntity(householdId, item.id(), ChangeKind.ADDED, userId)
            .withAmount(item.amount(), item.amount())
            .withKey(key));
  }

  @Override
  public void record(UUID householdId, Item item, ChangeKind kind, Effect effect, UUID userId) {
    changes.save(
        new ItemChangeEntity(householdId, item.id(), kind, userId)
            .withEffect(effect, item.amount()));
  }

  @Override
  public void recordReceived(
      UUID householdId, Item item, ChangeKind kind, Effect effect, UUID userId, UUID entryId) {
    changes.save(
        new ItemChangeEntity(householdId, item.id(), kind, userId)
            .withEffect(effect, item.amount())
            .finishing(entryId));
  }

  @Override
  public UUID recordOnce(
      UUID householdId,
      Item item,
      ChangeKind kind,
      Effect effect,
      UUID userId,
      UUID key,
      @Nullable UUID undoes) {
    return changes
        .saveAndFlush(
            new ItemChangeEntity(householdId, item.id(), kind, userId)
                .withEffect(effect, item.amount())
                .withKey(key)
                .undoing(undoes))
        .id();
  }

  @Override
  public Optional<ItemChange> findByKey(UUID householdId, UUID key) {
    return changes.findByKey(householdId, key).map(ItemChangeRow::toDomain);
  }

  @Override
  public Optional<UUID> itemOf(UUID householdId, UUID changeId) {
    return changes.itemOf(householdId, changeId);
  }

  @Override
  public Optional<ItemChange> find(UUID householdId, UUID changeId) {
    return changes.find(householdId, changeId).map(ItemChangeRow::toDomain);
  }

  @Override
  public List<ItemChange> list(
      UUID householdId, @Nullable UUID itemId, @Nullable UUID before, int limit) {
    return changes.list(householdId, itemId, before, Limit.of(limit)).stream()
        .map(ItemChangeRow::toDomain)
        .toList();
  }

  @Override
  public void removed(UUID householdId, Item item, UUID userId) {
    changes.save(
        new ItemChangeEntity(householdId, item.id(), ChangeKind.REMOVED, userId)
            .withAmount(null, item.amount()));
  }

  @Override
  public void removeAll(UUID householdId) {
    changes.deleteAllOf(householdId);
  }
}
