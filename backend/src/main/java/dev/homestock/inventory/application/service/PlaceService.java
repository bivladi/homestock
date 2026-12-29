package dev.homestock.inventory.application.service;

import dev.homestock.households.application.port.in.HouseholdAccess;
import dev.homestock.inventory.application.port.in.ManagePlaces;
import dev.homestock.inventory.application.port.out.PlaceStore;
import dev.homestock.inventory.domain.exception.NameTakenException;
import dev.homestock.inventory.domain.exception.PlaceNotFoundException;
import dev.homestock.inventory.domain.exception.TooManyPlacesException;
import dev.homestock.inventory.domain.exception.VersionConflictException;
import dev.homestock.inventory.domain.model.Place;
import dev.homestock.inventory.domain.model.PlaceName;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The places of a household. Every change holds the lock of the household, so names, the limit and
 * repeated requests are checked without another change in between.
 */
@Service
class PlaceService implements ManagePlaces {
  private static final Logger log = LoggerFactory.getLogger(PlaceService.class);
  private static final int MAX_PLACES = 50;

  private final HouseholdAccess access;
  private final PlaceStore places;

  PlaceService(HouseholdAccess access, PlaceStore places) {
    this.access = access;
    this.places = places;
  }

  @Override
  @Transactional(readOnly = true)
  public List<Place> list(UUID userId, UUID householdId) {
    access.requireMember(userId, householdId);
    return places.listOf(householdId);
  }

  @Override
  @Transactional
  public Place add(UUID userId, UUID householdId, UUID key, PlaceName name) {
    access.requireMayChangeItems(userId, householdId);
    var earlier = places.findByKey(householdId, key);
    if (earlier.isPresent()) {
      return earlier.get();
    }
    if (places.findByName(householdId, name).isPresent()) {
      throw new NameTakenException();
    }
    if (places.count(householdId) >= MAX_PLACES) {
      throw new TooManyPlacesException();
    }
    var place = places.add(householdId, key, name);
    log.info("Place {} added to household {} by user {}", place.id(), householdId, userId);
    return place;
  }

  @Override
  @Transactional
  public Place rename(UUID userId, UUID householdId, UUID placeId, long version, PlaceName name) {
    access.requireMayChangeItems(userId, householdId);
    var place = places.find(householdId, placeId).orElseThrow(PlaceNotFoundException::new);
    if (place.version() != version) {
      throw new VersionConflictException();
    }
    if (place.name().equals(name.value())) {
      return place;
    }
    // The same place may get its own name in other case.
    if (places.findByName(householdId, name).filter(p -> !p.id().equals(placeId)).isPresent()) {
      throw new NameTakenException();
    }
    var renamed = places.rename(placeId, name);
    log.info("Place {} of household {} renamed by user {}", placeId, householdId, userId);
    return renamed;
  }

  @Override
  @Transactional
  public void remove(UUID userId, UUID householdId, UUID placeId) {
    access.requireMayChangeItems(userId, householdId);
    var place = places.find(householdId, placeId).orElseThrow(PlaceNotFoundException::new);
    places.remove(place.id());
    log.info("Place {} removed from household {} by user {}", placeId, householdId, userId);
  }
}
