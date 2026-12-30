package dev.homestock.inventory.adapter.in.web;

import dev.homestock.contract.NewPlace;
import dev.homestock.contract.Place;
import dev.homestock.contract.PlaceChanges;
import dev.homestock.contract.PlacesApi;
import dev.homestock.identity.application.port.in.CurrentUser;
import dev.homestock.inventory.application.port.in.ManagePlaces;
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
  private final PlacesWebMapper mapper;

  PlacesController(ManagePlaces places, CurrentUser currentUser, PlacesWebMapper mapper) {
    this.places = places;
    this.currentUser = currentUser;
    this.mapper = mapper;
  }

  @Override
  public ResponseEntity<List<Place>> listPlaces(UUID householdId) {
    return ResponseEntity.ok(mapper.places(places.list(currentUser.id(), householdId)));
  }

  @Override
  public ResponseEntity<Place> addPlace(UUID idempotencyKey, UUID householdId, NewPlace newPlace) {
    var place = places.add(currentUser.id(), householdId, idempotencyKey, newPlace.name());
    return ResponseEntity.created(
            URI.create("/api/households/" + householdId + "/places/" + place.id()))
        .body(mapper.place(place));
  }

  @Override
  public ResponseEntity<Place> renamePlace(UUID householdId, UUID placeId, PlaceChanges changes) {
    var place =
        places.rename(currentUser.id(), householdId, placeId, changes.version(), changes.name());
    return ResponseEntity.ok(mapper.place(place));
  }

  @Override
  public ResponseEntity<Void> removePlace(UUID householdId, UUID placeId) {
    places.remove(currentUser.id(), householdId, placeId);
    return ResponseEntity.noContent().build();
  }
}
