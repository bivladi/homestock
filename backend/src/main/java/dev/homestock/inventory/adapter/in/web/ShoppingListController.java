package dev.homestock.inventory.adapter.in.web;

import dev.homestock.contract.Entry;
import dev.homestock.contract.EntryChanges;
import dev.homestock.contract.EntryStatus;
import dev.homestock.contract.NewEntry;
import dev.homestock.contract.ShoppingListApi;
import dev.homestock.identity.application.port.in.CurrentUser;
import dev.homestock.inventory.application.port.in.ManageShoppingList;
import java.net.URI;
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
  private final ShoppingListWebMapper mapper;

  ShoppingListController(
      ManageShoppingList list, CurrentUser currentUser, ShoppingListWebMapper mapper) {
    this.list = list;
    this.currentUser = currentUser;
    this.mapper = mapper;
  }

  @Override
  public ResponseEntity<List<Entry>> listEntries(UUID householdId, @Nullable EntryStatus status) {
    var found = list.list(currentUser.id(), householdId, mapper.status(status));
    return ResponseEntity.ok(mapper.entries(found));
  }

  @Override
  public ResponseEntity<Entry> addEntry(UUID idempotencyKey, UUID householdId, NewEntry newEntry) {
    var entry = list.add(currentUser.id(), householdId, idempotencyKey, mapper.add(newEntry));
    return ResponseEntity.created(
            URI.create("/api/households/" + householdId + "/shopping-list/entries/" + entry.id()))
        .body(mapper.entry(entry));
  }

  @Override
  public ResponseEntity<Entry> getEntry(UUID householdId, UUID entryId) {
    return ResponseEntity.ok(mapper.entry(list.get(currentUser.id(), householdId, entryId)));
  }

  @Override
  public ResponseEntity<Entry> changeEntry(UUID householdId, UUID entryId, EntryChanges changes) {
    var entry = list.change(currentUser.id(), householdId, entryId, mapper.change(changes));
    return ResponseEntity.ok(mapper.entry(entry));
  }

  @Override
  public ResponseEntity<Void> removeEntry(UUID householdId, UUID entryId) {
    list.remove(currentUser.id(), householdId, entryId);
    return ResponseEntity.noContent().build();
  }
}
