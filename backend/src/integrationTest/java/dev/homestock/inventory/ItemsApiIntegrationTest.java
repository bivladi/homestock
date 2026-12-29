package dev.homestock.inventory;

import static dev.homestock.TestApi.withoutInstance;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.TestApi;
import dev.homestock.TestApi.Answer;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

/** Spec 2.1, 2.6 and 3.4: the items of a household. */
class ItemsApiIntegrationTest extends InventoryTest {
  @Test
  void aViewerSeesItemsAndChangesNothing() {
    var item = idOf(add(member, "{'name': 'Milk'}"));

    assertThat(texts(get(viewer, "/items"), "name")).containsExactly("Milk");
    assertThat(get(viewer, "/items/" + item).body().get("name").asString()).isEqualTo("Milk");
    assertProblem(add(viewer, "{'name': 'Tea'}"), HttpStatus.FORBIDDEN, "not-allowed");
    assertProblem(
        change(viewer, item, "{'version': 0, 'minimum': 5}"), HttpStatus.FORBIDDEN, "not-allowed");
    assertProblem(delete(viewer, "/items/" + item), HttpStatus.FORBIDDEN, "not-allowed");
    assertThat(get(viewer, "/items/" + item).body().get("minimum").asInt()).isEqualTo(2);
  }

  @Test
  void aStrangerLearnsNothing() {
    var item = idOf(add(member, "{'name': 'Milk'}"));
    var changes = json("{'version': 0, 'name': 'Tea'}");
    List<Function<UUID, Answer>> calls =
        List.of(
            id -> api.call(HttpMethod.GET, path(id, "/items"), stranger, null),
            id -> api.add(path(id, "/items"), stranger, json("{'name': 'Tea'}")),
            id -> api.call(HttpMethod.GET, path(id, "/items/" + item), stranger, null),
            id -> api.call(HttpMethod.PATCH, path(id, "/items/" + item), stranger, changes),
            id -> api.call(HttpMethod.DELETE, path(id, "/items/" + item), stranger, null));
    for (var call : calls) {
      var here = call.apply(household);
      var nowhere = call.apply(UUID.randomUUID());
      assertProblem(here, HttpStatus.NOT_FOUND, "household-not-found");
      assertThat(withoutInstance(here.body())).isEqualTo(withoutInstance(nowhere.body()));
    }
  }

  @Test
  void needsAToken() {
    assertThat(api.call(HttpMethod.GET, path("/items"), null, null).status())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(api.add(path("/items"), null, json("{'name': 'A'}")).status())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void everyoneButAViewerManagesItems() {
    for (var token : List.of(member, admin, owner)) {
      var added = add(token, "{'name': 'Milk'}");
      assertThat(added.status()).isEqualTo(HttpStatus.CREATED);
      var item = idOf(added);
      assertThat(added.location()).isEqualTo(path("/items/" + item));

      var changed = change(token, item, "{'version': 0, 'name': 'Oat milk'}");
      assertThat(changed.status()).isEqualTo(HttpStatus.OK);
      assertThat(changed.body().get("version").asLong()).isEqualTo(1);

      assertThat(delete(token, "/items/" + item).status()).isEqualTo(HttpStatus.NO_CONTENT);
      assertThat(get(token, "/items").body()).isEmpty();
    }
  }

  @Test
  void aNameIsEnough() {
    var item = add(member, "{'name': ' Olive oil '}").body();
    assertThat(item.get("name").asString()).isEqualTo("Olive oil");
    assertThat(item.get("minimum").asInt()).isEqualTo(2);
    assertThat(item.get("low").asBoolean()).isFalse();
    assertThat(item.get("placeIds")).isEmpty();
    assertThat(item.get("version").asLong()).isZero();
    // Not counted, and without a unit.
    assertThat(item.has("amount")).isFalse();
    assertThat(item.has("unit")).isFalse();
  }

  @Test
  void keepsEverythingAPersonFillsIn() {
    var bathroom = newPlace("Bathroom");
    var added =
        add(
            member,
            "{'name': 'Toilet paper', 'unit': 'rolls', 'amount': 3, 'minimum': 4, 'placeIds': ['%s']}"
                .formatted(bathroom));
    var item = get(viewer, "/items/" + idOf(added)).body();
    assertThat(item).isEqualTo(added.body());
    assertThat(item.get("unit").asString()).isEqualTo("rolls");
    assertThat(item.get("amount").asInt()).isEqualTo(3);
    assertThat(item.get("minimum").asInt()).isEqualTo(4);
    assertThat(item.get("low").asBoolean()).isTrue();
    assertThat(item.get("placeIds").get(0).asString()).isEqualTo(bathroom.toString());
    assertThat(get(viewer, "/items").body().get(0)).isEqualTo(item);
  }

  @Test
  void sortsByNameWithoutRegardToCase() {
    for (var name : List.of("tea", "Milk", "apples", "Bread")) {
      add(member, "{'name': '" + name + "'}");
    }
    assertThat(texts(get(viewer, "/items"), "name"))
        .containsExactly("apples", "Bread", "Milk", "tea");
  }

  @ParameterizedTest
  @ValueSource(strings = {"milk", " Milk", "MILK\u200b"})
  void aNameIsTakenWhateverItsCaseAndSpaces(String name) {
    add(member, "{'name': 'Milk'}");
    var tea = idOf(add(member, "{'name': 'Tea'}"));

    assertProblem(add(member, "{'name': '" + name + "'}"), HttpStatus.CONFLICT, "name-taken");
    assertProblem(
        change(member, tea, "{'version': 0, 'name': '" + name + "'}"),
        HttpStatus.CONFLICT,
        "name-taken");
  }

  /** They look the same on the screen, and pasted text often has them. */
  @ParameterizedTest
  @ValueSource(
      strings = {
        "Caf\u00e9  au lait",
        "Caf\u00e9\u00a0au lait",
        "Caf\u00e9 au\u200b lait",
        "Cafe\u0301 au lait"
      })
  void aNameThatLooksTheSameIsTaken(String name) {
    add(member, "{'name': 'Caf\u00e9 au lait'}");
    assertProblem(add(member, "{'name': '" + name + "'}"), HttpStatus.CONFLICT, "name-taken");
  }

  /** One visible character, but more than the database can index. */
  @Test
  void refusesANameOfThousandsOfAccents() {
    var accents = new Random(1).ints(5000, 0x300, 0x340).mapToObj(Character::toString);
    var name = "a" + accents.collect(Collectors.joining());
    assertInvalid(add(member, "{'name': '" + name + "'}"), "invalid-item", "name");
    // Real names of 80 characters are far from that limit.
    var family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66";
    assertThat(add(member, "{'name': '" + family.repeat(80) + "'}").status())
        .isEqualTo(HttpStatus.CREATED);
  }

  @Test
  void changesTheCaseOfItsOwnName() {
    var item = idOf(add(member, "{'name': 'milk'}"));
    var changed = change(member, item, "{'version': 0, 'name': 'Milk'}");
    assertThat(changed.body().get("name").asString()).isEqualTo("Milk");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "name     | {'name': ' '}",
        "unit     | {'name': 'Milk', 'unit': 'aaaaaaaaaaaaaaaaaaaaa'}",
        "amount   | {'name': 'Milk', 'amount': -1}",
        "amount   | {'name': 'Milk', 'amount': 10000}",
        "minimum  | {'name': 'Milk', 'minimum': -1}",
        "minimum  | {'name': 'Milk', 'minimum': 10000}",
        "placeIds | {'name': 'Milk', 'placeIds': [null]}",
      })
  void namesTheFieldThatIsWrong(String field, String body) {
    assertInvalid(add(member, body), "invalid-item", field);
    assertThat(get(member, "/items").body()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"{}", "{'name': 'Milk', 'amount': 2.5}", "{'name': 'Milk', 'minimum': 1.5}"})
  void refusesWhatTheApiDoesNotDescribe(String body) {
    assertProblem(add(member, body), HttpStatus.BAD_REQUEST, "invalid-request");
  }

  @Test
  void allowsAThousandItems() {
    var insert =
        """
        insert into item (household_id, name, minimum)
        select ?, 'Item ' || n, 2 from generate_series(1, 999) n
        """;
    jdbc.sql(insert).param(household).update();
    assertThat(add(member, "{'name': 'Number 1000'}").status()).isEqualTo(HttpStatus.CREATED);
    assertThat(get(viewer, "/items").body()).hasSize(1000);
    var oneMore = add(member, "{'name': 'One more'}");
    assertProblem(oneMore, HttpStatus.CONFLICT, "too-many-items");

    delete(member, pathOfFirst());
    assertThat(add(member, "{'name': 'One more'}").status()).isEqualTo(HttpStatus.CREATED);
  }

  private String pathOfFirst() {
    return "/items/" + get(member, "/items").body().get(0).get("id").asString();
  }

  @Test
  void theSameKeyAddsOnceAndRecordsWhoDidIt() throws Exception {
    var key = UUID.randomUUID().toString();
    var body = json("{'name': 'Milk', 'amount': 3}");
    var both =
        TestApi.atOnce(
            () -> api.add(path("/items"), member, body, key),
            () -> api.add(path("/items"), member, body, key));
    var later = api.add(path("/items"), member, body, key);

    assertThat(both).extracting(Answer::status).containsOnly(HttpStatus.CREATED);
    assertThat(both).extracting(Answer::body).containsOnly(later.body());
    assertThat(get(member, "/items").body()).hasSize(1);
    assertThat(changes(idOf(later)))
        .containsExactly(
            Map.of(
                "kind",
                "ADDED",
                "user_id",
                api.userId(member),
                "amount_difference",
                3,
                "amount_after",
                3));
  }

  @Test
  void refusesAPlaceThatIsNotInThisHousehold() {
    var removed = newPlace("Attic");
    delete(member, "/places/" + removed);
    var other = newHousehold(member);
    var foreign = idOf(api.add(path(other, "/places"), member, json("{'name': 'Garage'}")));
    var kitchen = newPlace("Kitchen");
    var item = idOf(add(member, "{'name': 'Milk', 'placeIds': ['%s']}".formatted(kitchen)));

    for (var place : List.of(removed, foreign, UUID.randomUUID())) {
      var places = "'placeIds': ['%s', '%s']".formatted(kitchen, place);
      assertInvalid(add(member, "{'name': 'Tea', " + places + "}"), "invalid-item", "placeIds");
      assertInvalid(
          change(member, item, "{'version': 0, 'name': 'Oat milk', " + places + "}"),
          "invalid-item",
          "placeIds");
    }
    var kept = get(member, "/items/" + item).body();
    assertThat(kept.get("name").asString()).isEqualTo("Milk");
    assertThat(kept.get("placeIds")).hasSize(1);
    assertThat(get(member, "/items").body()).hasSize(1);
  }

  @Test
  void changesOnlyWhatIsSent() {
    var kitchen = newPlace("Kitchen");
    var item =
        idOf(
            add(
                member,
                "{'name': 'Milk', 'unit': 'l', 'amount': 3, 'minimum': 1, 'placeIds': ['%s']}"
                    .formatted(kitchen)));

    var renamed = change(member, item, "{'version': 0, 'name': 'Oat milk'}").body();
    assertThat(renamed.get("unit").asString()).isEqualTo("l");
    assertThat(renamed.get("amount").asInt()).isEqualTo(3);
    assertThat(renamed.get("minimum").asInt()).isEqualTo(1);
    assertThat(renamed.get("placeIds")).hasSize(1);

    var raised = change(member, item, "{'version': 1, 'minimum': 4, 'unit': ''}").body();
    assertThat(raised.get("low").asBoolean()).isTrue();
    assertThat(raised.has("unit")).isFalse();
    assertThat(raised.get("name").asString()).isEqualTo("Oat milk");

    // Places alone are a change too.
    var nowhere = change(member, item, "{'version': 2, 'placeIds': []}").body();
    assertThat(nowhere.get("placeIds")).isEmpty();
    assertThat(nowhere.get("version").asLong()).isEqualTo(3);
  }

  @Test
  void aChangeThatChangesNothingKeepsTheVersion() {
    var kitchen = newPlace("Kitchen");
    var item = idOf(add(member, "{'name': 'Milk', 'placeIds': ['%s']}".formatted(kitchen)));
    var same =
        change(
            member,
            item,
            "{'version': 0, 'name': ' Milk ', 'minimum': 2, 'placeIds': ['%s']}"
                .formatted(kitchen));
    assertThat(same.status()).isEqualTo(HttpStatus.OK);
    assertThat(same.body().get("version").asLong()).isZero();
  }

  @Test
  void refusesAChangeOfAnOldVersion() {
    var item = idOf(add(member, "{'name': 'Milk'}"));
    change(member, item, "{'version': 0, 'minimum': 3}");
    assertProblem(
        change(admin, item, "{'version': 0, 'minimum': 4}"),
        HttpStatus.CONFLICT,
        "version-conflict");
  }

  @Test
  void aRemovedItemIsGoneButNotForgotten() {
    var body = "{'name': 'Milk', 'amount': 3}";
    var item = idOf(add(member, body));
    assertThat(delete(admin, "/items/" + item).status()).isEqualTo(HttpStatus.NO_CONTENT);

    assertUnknown(item);
    assertThat(add(member, body).status()).isEqualTo(HttpStatus.CREATED);
    assertThat(changes(item)).extracting(c -> c.get("kind")).containsExactly("ADDED", "REMOVED");
    assertThat(changes(item)).extracting(c -> c.get("user_id")).last().isEqualTo(api.userId(admin));
  }

  @Test
  void anItemOfAnotherHouseholdLooksUnknown() {
    var other = newHousehold(member);
    var foreign = idOf(api.add(path(other, "/items"), member, json("{'name': 'Oil'}")));
    assertUnknown(foreign);
    assertUnknown(UUID.randomUUID());
    assertThat(api.call(HttpMethod.GET, path(other, "/items"), member, null).body()).hasSize(1);
  }

  /** The last line of defence, should Java have a bug. */
  @Test
  void theDatabaseRefusesWhatBreaksTheRules() {
    var item = idOf(add(member, "{'name': 'Milk'}"));
    var insert = "insert into item (household_id, name, amount, minimum) values (?, ?, ?, 2)";
    assertThatThrownBy(() -> jdbc.sql(insert).params(household, "milk", 1).update())
        .isInstanceOf(DuplicateKeyException.class);
    assertThatThrownBy(() -> jdbc.sql(insert).params(household, "Tea", -1).update())
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() ->
            jdbc.sql(
                    "insert into item_change (item_id, household_id, kind, user_id)"
                        + " values (?, ?, 'EATEN', ?)")
                .params(item, household, api.userId(member))
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private void assertUnknown(UUID item) {
    for (var answer :
        List.of(
            get(member, "/items/" + item),
            change(member, item, "{'version': 0, 'minimum': 5}"),
            delete(member, "/items/" + item))) {
      assertProblem(answer, HttpStatus.NOT_FOUND, "item-not-found");
    }
  }

  private List<Map<String, Object>> changes(UUID item) {
    return jdbc.sql(
            """
            select kind, user_id, amount_difference, amount_after
            from item_change where item_id = ? order by id
            """)
        .param(item)
        .query()
        .listOfRows();
  }

  private Answer add(String token, String body) {
    return api.add(path("/items"), token, json(body));
  }

  private Answer change(String token, UUID item, String body) {
    return patch(token, "/items/" + item, json(body));
  }
}
