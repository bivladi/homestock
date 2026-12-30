package dev.homestock.households.adapter.in.web;

import dev.homestock.contract.Household;
import dev.homestock.contract.HouseholdChanges;
import dev.homestock.contract.HouseholdSummary;
import dev.homestock.contract.HouseholdsApi;
import dev.homestock.contract.NewHousehold;
import dev.homestock.contract.Role;
import dev.homestock.households.application.port.in.ManageHouseholds;
import dev.homestock.households.domain.model.HouseholdChange;
import dev.homestock.households.domain.model.HouseholdDetails;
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

  HouseholdsController(ManageHouseholds households, CurrentUser currentUser) {
    this.households = households;
    this.currentUser = currentUser;
  }

  @Override
  public ResponseEntity<List<HouseholdSummary>> listHouseholds() {
    var list =
        households.list(userId()).stream()
            .map(one -> {
              var h = one.household();
              return new HouseholdSummary(h.id(), h.name(), role(h.role()), one.toBuy());
            })
            .toList();
    return ResponseEntity.ok(list);
  }

  @Override
  public ResponseEntity<Household> createHousehold(NewHousehold newHousehold) {
    var details =
        new HouseholdDetails(newHousehold.name(), newHousehold.timezone(), newHousehold.currency());
    var household = households.create(userId(), details);
    return ResponseEntity.created(URI.create("/api/households/" + household.id()))
        .body(household(household));
  }

  @Override
  public ResponseEntity<Household> getHousehold(UUID householdId) {
    return ResponseEntity.ok(household(households.get(userId(), householdId)));
  }

  @Override
  public ResponseEntity<Household> updateHousehold(UUID householdId, HouseholdChanges changes) {
    var change = new HouseholdChange(changes.name(), changes.timezone(), changes.currency());
    var household = households.change(userId(), householdId, changes.version(), change);
    return ResponseEntity.ok(household(household));
  }

  private UUID userId() {
    return currentUser.id();
  }

  static Household household(dev.homestock.households.domain.model.Household h) {
    return new Household(h.id(), h.name(), h.timezone(), h.currency(), h.version(), role(h.role()));
  }

  static Role role(dev.homestock.households.domain.enums.Role role) {
    return Role.valueOf(role.name());
  }
}
