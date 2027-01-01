package dev.homestock.inventory.adapter.out.persistence;

import dev.homestock.inventory.adapter.out.persistence.entity.EntryEntity;
import dev.homestock.inventory.adapter.out.persistence.entity.EntryRow;
import dev.homestock.inventory.adapter.out.persistence.entity.ToBuyCount;
import dev.homestock.inventory.adapter.out.persistence.repository.EntryJpaRepository;
import dev.homestock.inventory.application.port.out.EntryStore;
import dev.homestock.inventory.domain.enums.EntryStatus;
import dev.homestock.inventory.domain.model.Entry;
import dev.homestock.inventory.domain.model.NamedEntry;
import dev.homestock.inventory.domain.model.NewEntry;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
class EntryPersistenceAdapter implements EntryStore {
  private final EntryJpaRepository entries;

  EntryPersistenceAdapter(EntryJpaRepository entries) {
    this.entries = entries;
  }

  @Override
  public List<NamedEntry> list(UUID householdId, @Nullable EntryStatus status) {
    return entries.list(householdId, status).stream().map(EntryRow::toDomain).toList();
  }

  @Override
  public Optional<NamedEntry> find(UUID householdId, UUID entryId) {
    return entries.find(householdId, entryId).map(EntryRow::toDomain);
  }

  @Override
  public Optional<UUID> findByKey(UUID householdId, UUID key) {
    return entries.findIdByKey(householdId, key);
  }

  @Override
  public Optional<Subject> subjectOf(UUID householdId, UUID entryId) {
    return entries.subjectOf(householdId, entryId);
  }

  @Override
  public Optional<Entry> lock(UUID householdId, UUID entryId) {
    return entries.findLockedByHouseholdIdAndId(householdId, entryId).map(EntryEntity::entry);
  }

  @Override
  public long countAddedByPeople(UUID householdId) {
    return entries.countAddedByPeople(householdId);
  }

  @Override
  public Map<UUID, Integer> countToBuy(Set<UUID> householdIds) {
    return entries.countToBuy(householdIds).stream()
        .collect(Collectors.toMap(ToBuyCount::householdId, count -> (int) count.toBuy()));
  }

  @Override
  public UUID add(UUID householdId, NewEntry entry, UUID userId, UUID key) {
    var added = new EntryEntity(householdId, entry.itemId(), entry.text()).addedBy(userId, key);
    return entries.saveAndFlush(added).entry().id();
  }

  @Override
  public void save(Entry entry) {
    entries.findById(entry.id()).orElseThrow().change(entry);
    entries.flush();
  }

  @Override
  public Optional<Entry> open(UUID householdId, UUID itemId) {
    return entries.findOpen(householdId, itemId).map(EntryEntity::entry);
  }

  @Override
  public void addForLowItem(UUID householdId, UUID itemId) {
    entries.save(new EntryEntity(householdId, itemId, null));
  }

  @Override
  public void remove(UUID entryId) {
    entries.deleteById(entryId);
    // Now, because Hibernate would write other changes first, and an item has one open entry.
    entries.flush();
  }

  @Override
  public void removeAll(UUID householdId) {
    entries.deleteAllOf(householdId);
  }
}
