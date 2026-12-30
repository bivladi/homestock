package dev.homestock.inventory.application.port.in;

import dev.homestock.inventory.application.port.in.view.PlaceView;
import java.util.List;
import java.util.UUID;

/** What a person can do with the places of a household. The first argument is who asks. */
public interface ManagePlaces {
  /** Sorted by name. */
  List<PlaceView> list(UUID userId, UUID householdId);

  /**
   * Adds a place, once for each key.
   *
   * @param key chosen by the caller. The same key again adds nothing and returns the place it added
   */
  PlaceView add(UUID userId, UUID householdId, UUID key, String name);

  /** Renames the place if it still has the given version. The same name keeps the version. */
  PlaceView rename(UUID userId, UUID householdId, UUID placeId, long version, String name);

  void remove(UUID userId, UUID householdId, UUID placeId);
}
