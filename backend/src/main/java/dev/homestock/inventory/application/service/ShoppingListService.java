package dev.homestock.inventory.application.service;

import dev.homestock.households.application.port.in.HouseholdAccess;
import dev.homestock.inventory.application.port.in.ManageShoppingList;
import dev.homestock.inventory.application.port.in.command.AddEntry;
import dev.homestock.inventory.application.port.in.command.ChangeEntry;
import dev.homestock.inventory.application.port.in.view.EntryView;
import dev.homestock.inventory.application.port.out.EntryStore;
import dev.homestock.inventory.application.port.out.ItemChangeStore;
import dev.homestock.inventory.application.port.out.ItemStore;
import dev.homestock.inventory.domain.enums.ChangeKind;
import dev.homestock.inventory.domain.enums.EntryStatus;
import dev.homestock.inventory.domain.exception.AlreadyOnListException;
import dev.homestock.inventory.domain.exception.EntryIsDoneException;
import dev.homestock.inventory.domain.exception.EntryIsLowException;
import dev.homestock.inventory.domain.exception.EntryIsOrderedException;
import dev.homestock.inventory.domain.exception.EntryNotFoundException;
import dev.homestock.inventory.domain.exception.InvalidEntryException;
import dev.homestock.inventory.domain.exception.ItemNotFoundException;
import dev.homestock.inventory.domain.exception.TooManyEntriesException;
import dev.homestock.inventory.domain.exception.VersionConflictException;
import dev.homestock.inventory.domain.model.Entry;
import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ListEntry;
import dev.homestock.inventory.domain.model.NewEntry;
import dev.homestock.inventory.domain.policy.Effects;
import dev.homestock.inventory.domain.policy.ShoppingRules;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The "to buy" list. Every change locks the item of the entry, if it has one, and then the entry.
 * Adding locks the household before that, because of the limit.
 */
@Service
class ShoppingListService implements ManageShoppingList {
  private static final Logger log = LoggerFactory.getLogger(ShoppingListService.class);
  private static final int MAX_ADDED_BY_PEOPLE = 200;

  /** An entry and its item, both locked. */
  private record Locked(Entry entry, @Nullable Item item) {}

  private final HouseholdAccess access;
  private final ItemStore items;
  private final ItemChangeStore changes;
  private final EntryStore entries;
  private final LowItems lowItems;
  private final EntryViews views;

  ShoppingListService(
      HouseholdAccess access,
      ItemStore items,
      ItemChangeStore changes,
      EntryStore entries,
      LowItems lowItems,
      EntryViews views) {
    this.access = access;
    this.items = items;
    this.changes = changes;
    this.entries = entries;
    this.lowItems = lowItems;
    this.views = views;
  }

  @Override
  @Transactional(readOnly = true)
  public List<EntryView> list(UUID userId, UUID householdId, @Nullable EntryStatus status) {
    access.requireMember(userId, householdId);
    if (status == EntryStatus.DONE) {
      throw new InvalidEntryException("status", "What is done is not on the list.");
    }
    var found = entries.list(householdId, status);
    var byId =
        items.listOf(householdId).stream().collect(Collectors.toMap(Item::id, Function.identity()));
    return found.stream()
        .map(named -> new ListEntry(named, byId.get(named.entry().itemId())))
        // Its item was removed between the two queries.
        .filter(one -> one.item() != null || one.named().entry().itemId() == null)
        .map(views::view)
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public EntryView get(UUID userId, UUID householdId, UUID entryId) {
    access.requireMember(userId, householdId);
    return find(householdId, entryId);
  }

  @Override
  @Transactional
  public EntryView add(UUID userId, UUID householdId, UUID key, AddEntry added) {
    var entry = new NewEntry(added.itemId(), added.text());
    access.requireMayChangeItems(userId, householdId);
    var earlier = entries.findByKey(householdId, key);
    if (earlier.isPresent()) {
      return find(householdId, earlier.get());
    }
    var itemId = entry.itemId();
    if (itemId != null) {
      if (items.lock(householdId, itemId).isEmpty()) {
        throw new ItemNotFoundException();
      }
      if (entries.open(householdId, itemId).isPresent()) {
        throw new AlreadyOnListException();
      }
    }
    if (entries.countAddedByPeople(householdId) >= MAX_ADDED_BY_PEOPLE) {
      throw new TooManyEntriesException();
    }
    var id = entries.add(householdId, entry, userId, key);
    log.info("Entry {} added to the list of household {} by user {}", id, householdId, userId);
    return find(householdId, id);
  }

  @Override
  @Transactional
  public EntryView change(UUID userId, UUID householdId, UUID entryId, ChangeEntry change) {
    var status = change.status();
    var quantity = change.quantity();
    access.requireMayChangeAmounts(userId, householdId);
    var locked = lock(householdId, entryId);
    var entry = locked.entry();
    var item = locked.item();
    if (entry.version() != change.version()) {
      throw new VersionConflictException();
    }
    if (entry.status() == EntryStatus.DONE) {
      throw new EntryIsDoneException();
    }
    switch (status) {
      case TO_BUY -> {
        if (entry.status() == EntryStatus.ORDERED) {
          entries.save(entry.putBack(addedByAfterwards(entry, item, userId)));
        }
      }
      case ORDERED -> {
        var ordered = ShoppingRules.quantity(item, quantity);
        entries.save(entry.ordered(ordered, userId, Instant.now()));
      }
      case DONE -> {
        if (item == null) {
          entries.save(entry.done());
        } else {
          receive(householdId, entry, item, quantity, userId);
        }
      }
    }
    log.info("Entry {} of household {} is {}, by user {}", entryId, householdId, status, userId);
    return find(householdId, entryId);
  }

  @Override
  @Transactional
  public void remove(UUID userId, UUID householdId, UUID entryId) {
    access.requireMayChangeAmounts(userId, householdId);
    var locked = lock(householdId, entryId);
    switch (locked.entry().status()) {
      case DONE -> throw new EntryIsDoneException();
      case ORDERED -> throw new EntryIsOrderedException();
      case TO_BUY -> {
        if (!ShoppingRules.removable(locked.item(), locked.entry())) {
          throw new EntryIsLowException();
        }
      }
    }
    entries.remove(entryId);
    log.info("Entry {} removed from household {} by user {}", entryId, householdId, userId);
  }

  /** The app would soon take off what is not low. A person who puts it back wants it there. */
  private static @Nullable UUID addedByAfterwards(Entry entry, @Nullable Item item, UUID userId) {
    var stays = entry.addedBy() != null || (item != null && item.low());
    return stays ? entry.addedBy() : userId;
  }

  private void receive(
      UUID householdId, Entry entry, Item item, @Nullable Integer quantity, UUID userId) {
    var kind = entry.status() == EntryStatus.ORDERED ? ChangeKind.ARRIVED : ChangeKind.BOUGHT;
    var effect = Effects.receive(item, quantity);
    var after = items.save(item.after(effect));
    changes.recordReceived(householdId, after, kind, effect, userId, entry.id());
    entries.save(entry.done());
    lowItems.check(householdId, after);
  }

  private Locked lock(UUID householdId, UUID entryId) {
    var subject = entries.subjectOf(householdId, entryId).orElseThrow(EntryNotFoundException::new);
    var itemId = subject.itemId();
    var item =
        itemId == null
            ? null
            : items.lock(householdId, itemId).orElseThrow(EntryNotFoundException::new);
    var entry = entries.lock(householdId, entryId).orElseThrow(EntryNotFoundException::new);
    return new Locked(entry, item);
  }

  private EntryView find(UUID householdId, UUID entryId) {
    var named = entries.find(householdId, entryId).orElseThrow(EntryNotFoundException::new);
    var itemId = named.entry().itemId();
    var item =
        itemId == null
            ? null
            : items.find(householdId, itemId).orElseThrow(EntryNotFoundException::new);
    return views.view(new ListEntry(named, item));
  }
}
