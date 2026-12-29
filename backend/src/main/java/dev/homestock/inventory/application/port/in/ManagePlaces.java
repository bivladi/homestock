package dev.homestock.inventory.application.port.in;

import dev.homestock.inventory.domain.model.Place;
import dev.homestock.inventory.domain.model.PlaceName;
import java.util.List;
import java.util.UUID;

/** What a person can do with the places of a household. The first argument is who asks. */
public interface ManagePlaces {
  /** Sorted by name. */
  List<Place> list(UUID userId, UUID householdId);

  /**
   * Adds a place, once for each key.
   *
   * @param key chosen by the caller. The same key again adds nothing and returns the place it added
   */
  Place add(UUID userId, UUID householdId, UUID key, PlaceName name);

  /** Renames the place if it still has the given version. The same name keeps the version. */
  Place rename(UUID userId, UUID householdId, UUID placeId, long version, PlaceName name);

  void remove(UUID userId, UUID householdId, UUID placeId);
}
