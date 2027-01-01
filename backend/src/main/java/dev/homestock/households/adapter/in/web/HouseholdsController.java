package dev.homestock.households.adapter.in.web;

import dev.homestock.contract.Household;
import dev.homestock.contract.HouseholdChanges;
import dev.homestock.contract.HouseholdSummary;
import dev.homestock.contract.HouseholdsApi;
import dev.homestock.contract.NewHousehold;
import dev.homestock.households.application.port.in.ManageHouseholds;
import dev.homestock.identity.application.port.in.CurrentUser;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Translates between the contract and the household use cases. No rules live here. */
@RestController
class HouseholdsController implements HouseholdsApi {
  private final ManageHouseholds households;
  private final CurrentUser currentUser;
  private final HouseholdsWebMapper mapper;

  HouseholdsController(
      ManageHouseholds households, CurrentUser currentUser, HouseholdsWebMapper mapper) {
    this.households = households;
    this.currentUser = currentUser;
    this.mapper = mapper;
  }

  @Override
  public ResponseEntity<List<HouseholdSummary>> listHouseholds() {
    return ResponseEntity.ok(mapper.summaries(households.list(userId())));
  }

  @Override
  public ResponseEntity<Household> createHousehold(NewHousehold newHousehold) {
    var household = households.create(userId(), mapper.create(newHousehold));
    return ResponseEntity.created(URI.create("/api/households/" + household.id()))
        .body(mapper.household(household));
  }

  @Override
  public ResponseEntity<Household> getHousehold(UUID householdId) {
    return ResponseEntity.ok(mapper.household(households.get(userId(), householdId)));
  }

  @Override
  public ResponseEntity<Household> updateHousehold(UUID householdId, HouseholdChanges changes) {
    var household = households.change(userId(), householdId, mapper.change(changes));
    return ResponseEntity.ok(mapper.household(household));
  }

  @Override
  public ResponseEntity<Void> deleteHousehold(UUID householdId) {
    households.delete(userId(), householdId);
    return ResponseEntity.noContent().build();
  }

  private UUID userId() {
    return currentUser.id();
  }
}
