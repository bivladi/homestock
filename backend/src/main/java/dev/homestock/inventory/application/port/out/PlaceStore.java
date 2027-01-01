package dev.homestock.inventory.application.port.out;

import dev.homestock.inventory.domain.model.Place;
import dev.homestock.inventory.domain.model.PlaceName;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Keeps places. Every call needs a running transaction, and a change needs the household locked
 * first.
 */
public interface PlaceStore {
  /** Sorted by name. */
  List<Place> listOf(UUID householdId);

  Optional<Place> find(UUID householdId, UUID placeId);

  Optional<Place> findByKey(UUID householdId, UUID key);

  /** The place with this name, in upper or lower case. */
  Optional<Place> findByName(UUID householdId, PlaceName name);

  /** Whether each id is a place of the household. True for no ids. */
  boolean allExist(UUID householdId, Set<UUID> placeIds);

  long count(UUID householdId);

  Place add(UUID householdId, UUID key, PlaceName name);

  /** Counts the version up. */
  Place rename(UUID placeId, PlaceName name);

  void remove(UUID placeId);

  /** For deleting the household. */
  void removeAll(UUID householdId);
}
