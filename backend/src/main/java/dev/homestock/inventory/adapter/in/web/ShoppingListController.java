package dev.homestock.inventory.adapter.in.web;

import dev.homestock.contract.Entry;
import dev.homestock.contract.EntryChanges;
import dev.homestock.contract.EntryStatus;
import dev.homestock.contract.NewEntry;
import dev.homestock.contract.ShoppingListApi;
import dev.homestock.identity.application.port.in.CurrentUser;
import dev.homestock.inventory.application.port.in.ManageShoppingList;
import dev.homestock.inventory.domain.model.ListEntry;
import java.net.URI;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Translates between the contract and the use cases for the list. No rules live here. */
@RestController
class ShoppingListController implements ShoppingListApi {
  private final ManageShoppingList list;
  private final CurrentUser currentUser;

  ShoppingListController(ManageShoppingList list, CurrentUser currentUser) {
    this.list = list;
    this.currentUser = currentUser;
  }

  @Override
  public ResponseEntity<List<Entry>> listEntries(UUID householdId, @Nullable EntryStatus status) {
    var part = status == null ? null : status(status);
    return ResponseEntity.ok(
        list.list(currentUser.id(), householdId, part).stream()
            .map(ShoppingListController::entry)
            .toList());
  }

  @Override
  public ResponseEntity<Entry> addEntry(UUID idempotencyKey, UUID householdId, NewEntry newEntry) {
    var entry =
        list.add(
            currentUser.id(),
            householdId,
            idempotencyKey,
            new dev.homestock.inventory.domain.model.NewEntry(newEntry.itemId(), newEntry.text()));
    var id = entry.named().entry().id();
    return ResponseEntity.created(
            URI.create("/api/households/" + householdId + "/shopping-list/entries/" + id))
        .body(entry(entry));
  }

  @Override
  public ResponseEntity<Entry> getEntry(UUID householdId, UUID entryId) {
    return ResponseEntity.ok(entry(list.get(currentUser.id(), householdId, entryId)));
  }

  @Override
  public ResponseEntity<Entry> changeEntry(UUID householdId, UUID entryId, EntryChanges changes) {
    var entry =
        list.change(
            currentUser.id(),
            householdId,
            entryId,
            changes.version(),
            status(changes.status()),
            changes.quantity());
    return ResponseEntity.ok(entry(entry));
  }

  @Override
  public ResponseEntity<Void> removeEntry(UUID householdId, UUID entryId) {
    list.remove(currentUser.id(), householdId, entryId);
    return ResponseEntity.noContent().build();
  }

  private static dev.homestock.inventory.domain.enums.EntryStatus status(EntryStatus status) {
    return dev.homestock.inventory.domain.enums.EntryStatus.valueOf(status.name());
  }

  private static Entry entry(ListEntry listed) {
    var named = listed.named();
    var entry = named.entry();
    var item = listed.item();
    var orderedAt = entry.orderedAt();
    return new Entry(
        entry.id(),
        EntryStatus.valueOf(entry.status().name()),
        listed.name(),
        entry.itemId(),
        item == null ? null : item.details().unit(),
        item == null ? null : item.amount(),
        item == null ? null : item.details().minimum(),
        listed.low(),
        entry.quantity(),
        listed.suggestedQuantity(),
        named.addedBy(),
        named.orderedBy(),
        orderedAt == null ? null : orderedAt.atOffset(ZoneOffset.UTC),
        listed.removable(),
        named.finishedBy(),
        entry.version());
  }
}
