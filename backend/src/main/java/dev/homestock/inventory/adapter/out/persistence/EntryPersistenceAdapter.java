package dev.homestock.inventory.adapter.out.persistence;

import dev.homestock.inventory.adapter.out.persistence.entity.EntryEntity;
import dev.homestock.inventory.adapter.out.persistence.repository.EntryJpaRepository;
import dev.homestock.inventory.application.port.out.EntryStore;
import dev.homestock.inventory.domain.model.Entry;
import java.util.Optional;
import java.util.UUID;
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
}
