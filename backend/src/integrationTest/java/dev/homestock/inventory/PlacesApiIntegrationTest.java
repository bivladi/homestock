package dev.homestock.inventory;

import static dev.homestock.TestApi.withoutInstance;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.TestApi;
import dev.homestock.TestApi.Answer;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

/** Spec 2.2, 2.6 and 3.4: the places of a household. */
class PlacesApiIntegrationTest extends InventoryTest {
  @Test
  void aViewerSeesPlacesAndChangesNothing() {
    var place = idOf(add(member, "Bathroom"));

    assertThat(texts(get(viewer, "/places"), "name")).containsExactly("Bathroom");
    assertProblem(add(viewer, "Kitchen"), HttpStatus.FORBIDDEN, "not-allowed");
    assertProblem(rename(viewer, place, 0, "Bath"), HttpStatus.FORBIDDEN, "not-allowed");
    assertProblem(delete(viewer, "/places/" + place), HttpStatus.FORBIDDEN, "not-allowed");
    assertThat(texts(get(viewer, "/places"), "name")).containsExactly("Bathroom");
  }

  @Test
  void aStrangerLearnsNothing() {
    var place = idOf(add(member, "Bathroom"));
    var changes = json("{'version': 0, 'name': 'Bath'}");
    List<Function<UUID, Answer>> calls =
        List.of(
            id -> api.call(HttpMethod.GET, path(id, "/places"), stranger, null),
            id -> api.add(path(id, "/places"), stranger, json("{'name': 'Kitchen'}")),
            id -> api.call(HttpMethod.PATCH, path(id, "/places/" + place), stranger, changes),
            id -> api.call(HttpMethod.DELETE, path(id, "/places/" + place), stranger, null));
    for (var call : calls) {
      var here = call.apply(household);
      var nowhere = call.apply(UUID.randomUUID());
      assertProblem(here, HttpStatus.NOT_FOUND, "household-not-found");
      assertThat(withoutInstance(here.body())).isEqualTo(withoutInstance(nowhere.body()));
    }
  }

  @Test
  void needsAToken() {
    assertThat(api.call(HttpMethod.GET, path("/places"), null, null).status())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(api.add(path("/places"), null, json("{'name': 'A'}")).status())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void everyoneButAViewerManagesPlaces() {
    for (var token : List.of(member, admin, owner)) {
      var added = add(token, "Bathroom");
      assertThat(added.status()).isEqualTo(HttpStatus.CREATED);
      assertThat(added.location()).isEqualTo(path("/places/" + idOf(added)));
      assertThat(added.body().get("version").asLong()).isZero();

      var renamed = rename(token, idOf(added), 0, "Kitchen");
      assertThat(renamed.status()).isEqualTo(HttpStatus.OK);
      assertThat(renamed.body().get("name").asString()).isEqualTo("Kitchen");
      assertThat(renamed.body().get("version").asLong()).isEqualTo(1);

      assertThat(delete(token, "/places/" + idOf(added)).status()).isEqualTo(HttpStatus.NO_CONTENT);
      assertThat(get(token, "/places").body()).isEmpty();
    }
  }

  @Test
  void sortsByNameWithoutRegardToCase() {
    for (var name : List.of("storage", "Bathroom", "kitchen", "Attic")) {
      add(member, name);
    }
    assertThat(texts(get(viewer, "/places"), "name"))
        .containsExactly("Attic", "Bathroom", "kitchen", "storage");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "  ", "\u200b"})
  void refusesAnEmptyName(String name) {
    assertInvalid(add(member, name), "invalid-place", "name");
  }

  @Test
  void refusesANameOf81Characters() {
    assertInvalid(add(member, "a".repeat(81)), "invalid-place", "name");
    assertThat(add(member, "🏠".repeat(80)).status()).isEqualTo(HttpStatus.CREATED);
  }

  @Test
  void aNameIsTakenWhateverItsCaseAndSpaces() {
    add(member, "Bathroom");
    var kitchen = idOf(add(member, "Kitchen"));

    assertProblem(add(member, " BATHROOM "), HttpStatus.CONFLICT, "name-taken");
    assertProblem(rename(member, kitchen, 0, "bathroom"), HttpStatus.CONFLICT, "name-taken");
    add(member, "Top shelf");
    assertProblem(add(member, "Top \u00a0 shelf"), HttpStatus.CONFLICT, "name-taken");
    // Another household has its own names.
    var other = newHousehold(member);
    assertThat(api.add(path(other, "/places"), member, json("{'name': 'Bathroom'}")).status())
        .isEqualTo(HttpStatus.CREATED);
  }

  @Test
  void changesTheCaseOfItsOwnName() {
    var place = idOf(add(member, "bathroom"));
    var renamed = rename(member, place, 0, "Bathroom");
    assertThat(renamed.body().get("name").asString()).isEqualTo("Bathroom");
    // Nothing changes, so the version stays.
    assertThat(rename(member, place, 1, "Bathroom").body().get("version").asLong()).isEqualTo(1);
  }

  @Test
  void refusesAChangeOfAnOldVersion() {
    var place = idOf(add(member, "Bathroom"));
    rename(member, place, 0, "Bath");
    assertProblem(rename(admin, place, 0, "Washroom"), HttpStatus.CONFLICT, "version-conflict");
  }

  @Test
  void allowsFiftyPlaces() {
    for (var number = 1; number <= 50; number++) {
      assertThat(add(member, "Place " + number).status()).isEqualTo(HttpStatus.CREATED);
    }
    assertProblem(add(member, "One more"), HttpStatus.CONFLICT, "too-many-places");
  }

  @Test
  void theSameKeyAddsOnce() throws Exception {
    var key = UUID.randomUUID().toString();
    var body = json("{'name': 'Bathroom'}");
    var both =
        TestApi.atOnce(
            () -> api.add(path("/places"), member, body, key),
            () -> api.add(path("/places"), member, body, key));
    var later = api.add(path("/places"), member, body, key);

    assertThat(both).extracting(Answer::status).containsOnly(HttpStatus.CREATED);
    assertThat(both).extracting(Answer::body).containsOnly(later.body());
    assertThat(get(member, "/places").body()).hasSize(1);
  }

  @Test
  void needsAKeyThatIsAnId() {
    var body = json("{'name': 'Bathroom'}");
    assertProblem(
        api.add(path("/places"), member, body, null), HttpStatus.BAD_REQUEST, "invalid-request");
    assertProblem(
        api.add(path("/places"), member, body, "7"), HttpStatus.BAD_REQUEST, "invalid-request");
  }

  @Test
  void aPlaceOfAnotherHouseholdLooksUnknown() {
    var other = newHousehold(member);
    var foreign = idOf(api.add(path(other, "/places"), member, json("{'name': 'Garage'}")));
    for (var id : List.of(foreign, UUID.randomUUID())) {
      assertProblem(rename(member, id, 0, "X"), HttpStatus.NOT_FOUND, "place-not-found");
      assertProblem(delete(member, "/places/" + id), HttpStatus.NOT_FOUND, "place-not-found");
    }
    assertThat(api.call(HttpMethod.GET, path(other, "/places"), member, null).body()).hasSize(1);
  }

  @Test
  void countsTheItemsOfAPlaceAndTakesTheLabelOffThem() {
    var bathroom = newPlace("Bathroom");
    var kitchen = newPlace("Kitchen");
    var paper = addItem("Paper", bathroom, kitchen);
    var soap = addItem("Soap", bathroom);
    delete(member, "/items/" + addItem("Old brush", bathroom));

    var places = get(viewer, "/places").body();
    assertThat(places.get(0).get("itemCount").asLong()).isEqualTo(2);
    assertThat(places.get(1).get("itemCount").asLong()).isEqualTo(1);
    var renamed = rename(member, bathroom, 0, "Bath").body();
    assertThat(renamed.get("itemCount").asLong()).isEqualTo(2);

    delete(member, "/places/" + bathroom);

    var left = get(viewer, "/items/" + paper).body();
    assertThat(left.get("placeIds").valueStream().map(id -> id.asString()))
        .containsExactly(kitchen.toString());
    // Somebody may be editing the item at this moment. Their change stays possible.
    assertThat(left.get("version").asLong()).isZero();
    assertThat(get(viewer, "/items/" + soap).body().get("placeIds")).isEmpty();
  }

  private UUID addItem(String name, UUID... places) {
    var item = TestApi.JSON.createObjectNode().put("name", name);
    var ids = item.putArray("placeIds");
    for (var place : places) {
      ids.add(place.toString());
    }
    return idOf(api.add(path("/items"), member, item.toString()));
  }

  /** The last line of defence, should Java have a bug. */
  @Test
  void theDatabaseRefusesASecondPlaceWithTheName() {
    add(member, "Bathroom");
    var insert = "insert into place (household_id, name, idempotency_key) values (?, ?, uuidv7())";
    assertThatThrownBy(() -> jdbc.sql(insert).params(household, "bathroom").update())
        .isInstanceOf(DuplicateKeyException.class);
  }

  private Answer add(String token, String name) {
    return api.add(path("/places"), token, body(name).toString());
  }

  private Answer rename(String token, UUID place, long version, String name) {
    return patch(token, "/places/" + place, body(name).put("version", version).toString());
  }

  private static tools.jackson.databind.node.ObjectNode body(String name) {
    return TestApi.JSON.createObjectNode().put("name", name);
  }
}
