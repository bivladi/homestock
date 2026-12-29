package dev.homestock.inventory.adapter.in.web;

import dev.homestock.contract.NewPlace;
import dev.homestock.contract.Place;
import dev.homestock.contract.PlaceChanges;
import dev.homestock.contract.PlacesApi;
import dev.homestock.identity.application.port.in.CurrentUser;
import dev.homestock.inventory.application.port.in.ManagePlaces;
import dev.homestock.inventory.domain.model.PlaceName;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Translates between the contract and the use cases for places. No rules live here. */
@RestController
class PlacesController implements PlacesApi {
  private final ManagePlaces places;
  private final CurrentUser currentUser;

  PlacesController(ManagePlaces places, CurrentUser currentUser) {
    this.places = places;
    this.currentUser = currentUser;
  }

  @Override
  public ResponseEntity<List<Place>> listPlaces(UUID householdId) {
    return ResponseEntity.ok(
        places.list(currentUser.id(), householdId).stream().map(PlacesController::place).toList());
  }

  @Override
  public ResponseEntity<Place> addPlace(UUID idempotencyKey, UUID householdId, NewPlace newPlace) {
    var place =
        places.add(currentUser.id(), householdId, idempotencyKey, new PlaceName(newPlace.name()));
    return ResponseEntity.created(
            URI.create("/api/households/" + householdId + "/places/" + place.id()))
        .body(place(place));
  }

  @Override
  public ResponseEntity<Place> renamePlace(UUID householdId, UUID placeId, PlaceChanges changes) {
    var place =
        places.rename(
            currentUser.id(),
            householdId,
            placeId,
            changes.version(),
            new PlaceName(changes.name()));
    return ResponseEntity.ok(place(place));
  }

  @Override
  public ResponseEntity<Void> removePlace(UUID householdId, UUID placeId) {
    places.remove(currentUser.id(), householdId, placeId);
    return ResponseEntity.noContent().build();
  }

  private static Place place(dev.homestock.inventory.domain.model.Place place) {
    return new Place(place.id(), place.name(), place.itemCount(), place.version());
  }
}
