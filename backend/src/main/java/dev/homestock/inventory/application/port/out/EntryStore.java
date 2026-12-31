package dev.homestock.inventory.application.port.out;

import dev.homestock.inventory.domain.enums.EntryStatus;
import dev.homestock.inventory.domain.model.Entry;
import dev.homestock.inventory.domain.model.NamedEntry;
import dev.homestock.inventory.domain.model.NewEntry;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Keeps the "to buy" list. Every call needs a running transaction. Whoever changes the entry of an
 * item holds the lock of that item, and takes it before the one of the entry.
 */
public interface EntryStore {
  /**
   * What an entry is about.
   *
   * @param itemId null for a text
   */
  record Subject(@Nullable UUID itemId) {}

  /**
   * Open entries, oldest first.
   *
   * @param status null for all of them
   */
  List<NamedEntry> list(UUID householdId, @Nullable EntryStatus status);

  Optional<NamedEntry> find(UUID householdId, UUID entryId);

  /** The entry that was added with this key. */
  Optional<UUID> findByKey(UUID householdId, UUID key);

  /** For locking the item before anything else of the entry is read. */
  Optional<Subject> subjectOf(UUID householdId, UUID entryId);

  /** The entry as it is now. Until the transaction ends, nobody else changes it. */
  Optional<Entry> lock(UUID householdId, UUID entryId);

  /** The entry of the item that is to buy or on its way. There is at most one. */
  Optional<Entry> open(UUID householdId, UUID itemId);

  /** Open ones only. */
  long countAddedByPeople(UUID householdId);

  /** How many entries are to buy, without those on their way. A household with none is missing. */
  Map<UUID, Integer> countToBuy(Set<UUID> householdIds);

  /** Adds an entry that nobody asked for. */
  void addForLowItem(UUID householdId, UUID itemId);

  UUID add(UUID householdId, NewEntry entry, UUID userId, UUID key);

  /** Keeps a changed entry. Its version counts up by one, unless nothing is new. */
  void save(Entry entry);

  void remove(UUID entryId);

  /** For deleting the household, after the changes, which refer to entries. */
  void removeAll(UUID householdId);
}
