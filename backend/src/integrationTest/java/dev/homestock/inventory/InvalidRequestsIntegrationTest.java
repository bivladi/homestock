package dev.homestock.inventory;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/**
 * What a request says is checked before who sends it, so everybody gets the same answer to a wrong
 * value, and nobody learns from it whether there is such a household.
 */
class InvalidRequestsIntegrationTest extends InventoryTest {
  @Test
  void aWrongValueIsRefusedBeforeTheRoleIsChecked() {
    var item = "/items/" + newItem("{'name': 'Milk'}");
    var place = "/places/" + newPlace("Kitchen");
    for (var caller : List.of(viewer, stranger)) {
      assertInvalid(api.add(path("/items"), caller, json("{'name': ' '}")), "invalid-item", "name");
      assertInvalid(
          patch(caller, item, json("{'version': 0, 'amount': -1}")), "invalid-item", "amount");
      assertInvalid(
          api.add(path("/places"), caller, json("{'name': ' '}")), "invalid-place", "name");
      assertInvalid(
          patch(caller, place, json("{'version': 0, 'name': ' '}")), "invalid-place", "name");
      assertInvalid(
          api.add(path("/shopping-list/entries"), caller, json("{'text': ' '}")),
          "invalid-entry",
          "text");
      var invitation = json("{'email': 'nobody', 'role': 'VIEWER'}");
      assertInvalid(
          api.call(HttpMethod.POST, path("/invitations"), caller, invitation),
          "invalid-invitation",
          "email");
    }
  }

  /** JSON can hold a null in a list, whatever the contract says. */
  @Test
  void aPlaceThatIsNullIsRefusedInAChangeToo() {
    var item = "/items/" + newItem("{'name': 'Milk'}");

    assertInvalid(
        patch(member, item, json("{'version': 0, 'placeIds': [null]}")),
        "invalid-item",
        "placeIds");
  }
}
