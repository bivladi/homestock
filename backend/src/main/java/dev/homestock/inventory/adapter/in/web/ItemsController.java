package dev.homestock.inventory.adapter.in.web;

import dev.homestock.contract.Item;
import dev.homestock.contract.ItemChanges;
import dev.homestock.contract.ItemsApi;
import dev.homestock.contract.NewItem;
import dev.homestock.identity.application.port.in.CurrentUser;
import dev.homestock.inventory.application.port.in.ManageItems;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Translates between the contract and the use cases for items. No rules live here. */
@RestController
class ItemsController implements ItemsApi {
  private final ManageItems items;
  private final CurrentUser currentUser;
  private final ItemsWebMapper mapper;

  ItemsController(ManageItems items, CurrentUser currentUser, ItemsWebMapper mapper) {
    this.items = items;
    this.currentUser = currentUser;
    this.mapper = mapper;
  }

  @Override
  public ResponseEntity<List<Item>> listItems(UUID householdId) {
    return ResponseEntity.ok(mapper.items(items.list(currentUser.id(), householdId)));
  }

  @Override
  public ResponseEntity<Item> addItem(UUID idempotencyKey, UUID householdId, NewItem newItem) {
    var item = items.add(currentUser.id(), householdId, idempotencyKey, mapper.add(newItem));
    return ResponseEntity.created(
            URI.create("/api/households/" + householdId + "/items/" + item.id()))
        .body(mapper.item(item));
  }

  @Override
  public ResponseEntity<Item> getItem(UUID householdId, UUID itemId) {
    return ResponseEntity.ok(mapper.item(items.get(currentUser.id(), householdId, itemId)));
  }

  @Override
  public ResponseEntity<Item> changeItem(UUID householdId, UUID itemId, ItemChanges changes) {
    var item = items.change(currentUser.id(), householdId, itemId, mapper.change(changes));
    return ResponseEntity.ok(mapper.item(item));
  }

  @Override
  public ResponseEntity<Void> removeItem(UUID householdId, UUID itemId) {
    items.remove(currentUser.id(), householdId, itemId);
    return ResponseEntity.noContent().build();
  }
}
