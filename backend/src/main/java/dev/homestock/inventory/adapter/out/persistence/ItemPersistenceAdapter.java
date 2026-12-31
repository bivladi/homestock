package dev.homestock.inventory.adapter.out.persistence;

import dev.homestock.inventory.adapter.out.persistence.entity.ItemEntity;
import dev.homestock.inventory.adapter.out.persistence.repository.ItemJpaRepository;
import dev.homestock.inventory.application.port.out.ItemStore;
import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.NewItem;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
class ItemPersistenceAdapter implements ItemStore {
  private final ItemJpaRepository items;

  ItemPersistenceAdapter(ItemJpaRepository items) {
    this.items = items;
  }

  @Override
  public List<Item> listOf(UUID householdId) {
    return items.listOf(householdId).stream().map(ItemEntity::item).toList();
  }

  @Override
  public Optional<Item> find(UUID householdId, UUID itemId) {
    return items
        .findByHouseholdIdAndIdAndRemovedAtIsNull(householdId, itemId)
        .map(ItemEntity::item);
  }

  @Override
  public Optional<Item> lock(UUID householdId, UUID itemId) {
    return items
        .findLockedByHouseholdIdAndIdAndRemovedAtIsNull(householdId, itemId)
        .map(ItemEntity::item);
  }

  @Override
  public Optional<UUID> findByName(UUID householdId, String name) {
    return items.findIdByName(householdId, name);
  }

  @Override
  public long count(UUID householdId) {
    return items.countByHouseholdIdAndRemovedAtIsNull(householdId);
  }

  @Override
  public Item add(UUID householdId, NewItem item) {
    return items.saveAndFlush(new ItemEntity(householdId, item)).item();
  }

  @Override
  public Item save(Item item) {
    var entity = items.findById(item.id()).orElseThrow();
    entity.change(item);
    // Written now, so that the answer has the new version.
    items.flush();
    return entity.item();
  }

  @Override
  public void remove(UUID itemId) {
    items.findById(itemId).orElseThrow().remove(Instant.now());
  }

  @Override
  public void lockAll(UUID householdId) {
    items.findAllLockedByHouseholdIdOrderById(householdId);
  }

  @Override
  public void removeAll(UUID householdId) {
    items.deleteAllOf(householdId);
  }
}
