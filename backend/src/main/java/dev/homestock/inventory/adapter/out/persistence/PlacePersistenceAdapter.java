package dev.homestock.inventory.adapter.out.persistence;

import dev.homestock.inventory.adapter.out.persistence.entity.PlaceEntity;
import dev.homestock.inventory.adapter.out.persistence.repository.ItemJpaRepository;
import dev.homestock.inventory.adapter.out.persistence.repository.ItemJpaRepository.PlaceCount;
import dev.homestock.inventory.adapter.out.persistence.repository.PlaceJpaRepository;
import dev.homestock.inventory.application.port.out.PlaceStore;
import dev.homestock.inventory.domain.model.Place;
import dev.homestock.inventory.domain.model.PlaceName;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
class PlacePersistenceAdapter implements PlaceStore {
  private final PlaceJpaRepository places;
  private final ItemJpaRepository items;

  PlacePersistenceAdapter(PlaceJpaRepository places, ItemJpaRepository items) {
    this.places = places;
    this.items = items;
  }

  @Override
  public List<Place> listOf(UUID householdId) {
    var counts = itemCounts(householdId);
    return places.listOf(householdId).stream()
        .map(place -> place.place(counts.getOrDefault(place.id(), 0L)))
        .toList();
  }

  @Override
  public Optional<Place> find(UUID householdId, UUID placeId) {
    return places.findByHouseholdIdAndId(householdId, placeId).map(this::place);
  }

  @Override
  public Optional<Place> findByKey(UUID householdId, UUID key) {
    return places.findByHouseholdIdAndIdempotencyKey(householdId, key).map(this::place);
  }

  @Override
  public Optional<Place> findByName(UUID householdId, PlaceName name) {
    return places.findByName(householdId, name.value()).map(this::place);
  }

  @Override
  public boolean allExist(UUID householdId, Set<UUID> placeIds) {
    return places.countByHouseholdIdAndIdIn(householdId, placeIds) == placeIds.size();
  }

  @Override
  public long count(UUID householdId) {
    return places.countByHouseholdId(householdId);
  }

  @Override
  public Place add(UUID householdId, UUID key, PlaceName name) {
    return places.save(new PlaceEntity(householdId, key, name)).place(0);
  }

  @Override
  public Place rename(UUID placeId, PlaceName name) {
    var place = places.findById(placeId).orElseThrow();
    place.rename(name);
    // Written now, so that the answer has the new version.
    places.flush();
    return place(place);
  }

  @Override
  public void remove(UUID placeId) {
    places.deleteById(placeId);
  }

  private Place place(PlaceEntity place) {
    return place.place(itemCounts(place.householdId()).getOrDefault(place.id(), 0L));
  }

  private Map<UUID, Long> itemCounts(UUID householdId) {
    return items.countByPlace(householdId).stream()
        .collect(Collectors.toMap(PlaceCount::getPlaceId, PlaceCount::getItems));
  }

  @Override
  public void removeAll(UUID householdId) {
    places.deleteAllOf(householdId);
  }
}
