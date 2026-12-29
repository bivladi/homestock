package dev.homestock.inventory.adapter.out.persistence;

import dev.homestock.inventory.adapter.out.persistence.entity.PlaceEntity;
import dev.homestock.inventory.adapter.out.persistence.repository.PlaceJpaRepository;
import dev.homestock.inventory.application.port.out.PlaceStore;
import dev.homestock.inventory.domain.model.Place;
import dev.homestock.inventory.domain.model.PlaceName;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
class PlacePersistenceAdapter implements PlaceStore {
  private final PlaceJpaRepository places;

  PlacePersistenceAdapter(PlaceJpaRepository places) {
    this.places = places;
  }

  @Override
  public List<Place> listOf(UUID householdId) {
    return places.listOf(householdId).stream().map(PlaceEntity::place).toList();
  }

  @Override
  public Optional<Place> find(UUID householdId, UUID placeId) {
    return places.findByHouseholdIdAndId(householdId, placeId).map(PlaceEntity::place);
  }

  @Override
  public Optional<Place> findByKey(UUID householdId, UUID key) {
    return places.findByHouseholdIdAndIdempotencyKey(householdId, key).map(PlaceEntity::place);
  }

  @Override
  public Optional<Place> findByName(UUID householdId, PlaceName name) {
    return places.findByName(householdId, name.value()).map(PlaceEntity::place);
  }

  @Override
  public long count(UUID householdId) {
    return places.countByHouseholdId(householdId);
  }

  @Override
  public Place add(UUID householdId, UUID key, PlaceName name) {
    return places.save(new PlaceEntity(householdId, key, name)).place();
  }

  @Override
  public Place rename(UUID placeId, PlaceName name) {
    var place = places.findById(placeId).orElseThrow();
    place.rename(name);
    // Written now, so that the answer has the new version.
    places.flush();
    return place.place();
  }

  @Override
  public void remove(UUID placeId) {
    places.deleteById(placeId);
  }
}
