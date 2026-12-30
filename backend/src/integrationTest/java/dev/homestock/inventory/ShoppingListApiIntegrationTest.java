package dev.homestock.inventory;

import static dev.homestock.TestApi.withoutInstance;
import static org.assertj.core.api.Assertions.assertThat;

import dev.homestock.TestApi;
import dev.homestock.TestApi.Answer;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;

/** Spec 2.4 and 3.4: seeing the "to buy" list, adding to it and taking things off it. */
class ShoppingListApiIntegrationTest extends InventoryTest {
  @Autowired EntityManagerFactory entityManagers;

  private static final String LIST = "/shopping-list/entries";

  @Test
  void aViewerSeesTheListAndChangesNothing() {
    var entry = idOf(addText("Candles"));
    assertThat(texts(get(viewer, LIST), "name")).containsExactly("Candles");
    assertThat(get(viewer, LIST + "/" + entry).status()).isEqualTo(HttpStatus.OK);
    for (var refused :
        List.of(
            api.add(path(LIST), viewer, json("{'text': 'Tea'}")),
            patch(viewer, LIST + "/" + entry, json("{'version': 0, 'status': 'DONE'}")),
            delete(viewer, LIST + "/" + entry))) {
      assertProblem(refused, HttpStatus.FORBIDDEN, "not-allowed");
    }
    assertThat(texts(get(viewer, LIST), "status")).containsExactly("TO_BUY");
  }

  @Test
  void aStrangerLearnsNothing() {
    var entry = LIST + "/" + idOf(addText("Candles"));
    var order = json("{'version': 0, 'status': 'ORDERED'}");
    List<Function<UUID, Answer>> calls =
        List.of(
            id -> api.call(HttpMethod.GET, path(id, LIST), stranger, null),
            id -> api.call(HttpMethod.GET, path(id, entry), stranger, null),
            id -> api.add(path(id, LIST), stranger, json("{'text': 'Tea'}")),
            id -> api.call(HttpMethod.PATCH, path(id, entry), stranger, order),
            id -> api.call(HttpMethod.DELETE, path(id, entry), stranger, null));
    for (var call : calls) {
      var here = call.apply(household);
      var nowhere = call.apply(UUID.randomUUID());
      assertProblem(here, HttpStatus.NOT_FOUND, "household-not-found");
      assertThat(withoutInstance(here.body())).isEqualTo(withoutInstance(nowhere.body()));
    }
  }

  @Test
  void needsATokenAndAKey() {
    assertThat(api.call(HttpMethod.GET, path(LIST), null, null).status())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    assertProblem(
        api.add(path(LIST), member, json("{'text': 'Tea'}"), null),
        HttpStatus.BAD_REQUEST,
        "invalid-request");
  }

  @Test
  void showsWhyAnItemIsOnTheList() {
    var item = newItem("{'name': 'Milk', 'unit': 'litres', 'amount': 1, 'minimum': 4}");
    var entry = get(viewer, LIST).body().get(0);
    assertThat(entry.get("status").asString()).isEqualTo("TO_BUY");
    assertThat(entry.get("name").asString()).isEqualTo("Milk");
    assertThat(entry.get("itemId").asString()).isEqualTo(item.toString());
    assertThat(entry.get("unit").asString()).isEqualTo("litres");
    assertThat(entry.get("amount").asInt()).isEqualTo(1);
    assertThat(entry.get("minimum").asInt()).isEqualTo(4);
    assertThat(entry.get("low").asBoolean()).isTrue();
    assertThat(entry.get("suggestedQuantity").asInt()).isEqualTo(3);
    assertThat(entry.get("removable").asBoolean()).isFalse();
    for (var missing : List.of("quantity", "addedBy", "orderedBy", "orderedAt", "changeId")) {
      assertThat(entry.has(missing)).as(missing).isFalse();
    }
  }

  @Test
  void addsAnItemAndAText() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var milk = addItem(item);
    assertThat(milk.status()).isEqualTo(HttpStatus.CREATED);
    assertThat(milk.location()).isEqualTo(path(LIST + "/" + idOf(milk)));
    assertThat(milk.body().get("addedBy").asString()).isEqualTo("The MEMBER");
    assertThat(milk.body().get("removable").asBoolean()).isTrue();
    assertThat(milk.body().get("suggestedQuantity").asInt()).isEqualTo(1);

    var candles = addText("  Birthday   candles ").body();
    assertThat(candles.get("name").asString()).isEqualTo("Birthday candles");
    assertThat(candles.get("low").asBoolean()).isFalse();
    assertThat(candles.has("itemId")).isFalse();
    assertThat(candles.has("suggestedQuantity")).isFalse();
    assertThat(texts(get(member, LIST), "name")).containsExactly("Milk", "Birthday candles");
    assertThat(get(member, LIST + "/" + candles.get("id").asString()).body()).isEqualTo(candles);
  }

  @Test
  void theSameTapAddsOnce() throws Exception {
    var key = UUID.randomUUID().toString();
    var body = json("{'text': 'Candles'}");
    var both =
        TestApi.atOnce(
            () -> api.add(path(LIST), member, body, key),
            () -> api.add(path(LIST), member, body, key));
    assertThat(both).extracting(Answer::status).containsOnly(HttpStatus.CREATED);
    assertThat(both.get(0).body()).isEqualTo(both.get(1).body());
    assertThat(get(member, LIST).body()).hasSize(1);
  }

  @Test
  void nothingRemembersAnEntryThatWasRemoved() {
    var key = UUID.randomUUID().toString();
    var first = api.add(path(LIST), member, json("{'text': 'Tea'}"), key);
    remove(first.body());
    var second = api.add(path(LIST), member, json("{'text': 'Tea'}"), key);
    assertThat(second.status()).isEqualTo(HttpStatus.CREATED);
    assertThat(idOf(second)).isNotEqualTo(idOf(first));
    assertThat(get(member, LIST).body()).hasSize(1);
  }

  @Test
  void householdsSayHowManyThingsAreToBuy() {
    addText("Candles");
    order(addText("Tea").body(), null);
    done(addText("Salt").body(), null);
    newItem("{'name': 'Milk', 'amount': 1}");
    var empty = newHousehold(member);
    var others = newHousehold(stranger);
    api.add(path(others, LIST), stranger, json("{'text': 'Tea'}"));

    var counts =
        api.call(HttpMethod.GET, "/api/households", member, null)
            .body()
            .valueStream()
            .collect(
                Collectors.toMap(
                    one -> UUID.fromString(one.get("id").asString()),
                    one -> one.get("toBuy").asInt()));
    assertThat(counts).containsOnly(Map.entry(household, 2), Map.entry(empty, 0));
  }

  /** Other tests may run statements too, but not at the same time as this one. */
  @Test
  void moreEntriesOrHouseholdsNeedNoMoreQueries() {
    addText("Candles");
    newItem("{'name': 'Milk', 'amount': 1}");
    var list = statementsOf(() -> get(member, LIST));
    var households = statementsOf(() -> api.call(HttpMethod.GET, "/api/households", member, null));
    for (var i = 0; i < 5; i++) {
      addText("Thing " + i);
      newItem("{'name': 'Tea %d', 'amount': 1}".formatted(i));
      var other = newHousehold(member);
      api.add(path(other, LIST), member, json("{'text': 'Tea'}"));
    }
    assertThat(list).isPositive();
    assertThat(statementsOf(() -> get(member, LIST))).isEqualTo(list);
    assertThat(statementsOf(() -> api.call(HttpMethod.GET, "/api/households", member, null)))
        .isEqualTo(households);
  }

  private long statementsOf(Supplier<Answer> call) {
    var statistics = entityManagers.unwrap(SessionFactory.class).getStatistics();
    statistics.setStatisticsEnabled(true);
    try {
      statistics.clear();
      assertThat(call.get().status()).isEqualTo(HttpStatus.OK);
      return statistics.getPrepareStatementCount();
    } finally {
      statistics.setStatisticsEnabled(false);
    }
  }

  @Test
  void anItemIsOnTheListOnce() {
    var low = newItem("{'name': 'Milk', 'amount': 1}");
    assertProblem(addItem(low), HttpStatus.CONFLICT, "already-on-list");
    var fine = newItem("{'name': 'Tea', 'amount': 5}");
    var entry = addItem(fine);
    assertProblem(addItem(fine), HttpStatus.CONFLICT, "already-on-list");
    patch(
        member,
        LIST + "/" + idOf(entry),
        json("{'version': 0, 'status': 'ORDERED', 'quantity': 1}"));
    assertProblem(addItem(fine), HttpStatus.CONFLICT, "already-on-list");
  }

  @Test
  void onlyItemsOfThisHouseholdCanBeAdded() {
    var removed = newItem("{'name': 'Tea', 'amount': 3}");
    delete(member, "/items/" + removed);
    var other = newHousehold(member);
    var foreign = idOf(api.add(path(other, "/items"), member, json("{'name': 'Salt'}")));
    for (var item : List.of(removed, foreign, UUID.randomUUID())) {
      assertProblem(addItem(item), HttpStatus.NOT_FOUND, "item-not-found");
    }
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "{}",
        "{'text': 'Tea', 'itemId': '01a2c25e-3b0d-7819-bd3a-ad3941ec45e7'}",
        "{'text': '  '}",
        "{'text': 'one\\ntwo'}",
      })
  void namesTheTextWhenItIsWrong(String body) {
    assertInvalid(api.add(path(LIST), member, json(body)), "invalid-entry", "text");
  }

  @Test
  void aTextHas80CharactersAsPeopleCountThem() {
    assertThat(addText("👨‍👩‍👧‍👦".repeat(80)).status()).isEqualTo(HttpStatus.CREATED);
    var tooLong = addText("a".repeat(81));
    assertInvalid(tooLong, "invalid-entry", "text");
    assertThat(tooLong.body().get("detail").asString()).startsWith("The text must have");
  }

  @Test
  void peopleCanAdd200Entries() {
    newItem("{'name': 'Milk', 'amount': 1}");
    jdbc.sql(
            """
            insert into shopping_list_entry (household_id, text, status, added_by)
            select ?, 'Thing ' || n, case when n > 199 then 'DONE' else 'TO_BUY' end, ?
            from generate_series(1, 250) n
            """)
        .params(household, api.userId(member))
        .update();
    assertThat(addText("The last one").status()).isEqualTo(HttpStatus.CREATED);
    assertProblem(addText("One more"), HttpStatus.CONFLICT, "too-many-entries");
    // The app still adds what is low.
    newItem("{'name': 'Tea', 'amount': 0}");
    assertThat(get(member, LIST).body()).hasSize(202);
  }

  @Test
  void takesOffWhatIsNotNeeded() {
    var text = idOf(addText("Candles"));
    assertThat(delete(admin, LIST + "/" + text).status()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(get(member, LIST).body()).isEmpty();
    assertProblem(delete(admin, LIST + "/" + text), HttpStatus.NOT_FOUND, "entry-not-found");

    newItem("{'name': 'Milk', 'amount': 1}");
    var low = entry("Milk");
    assertProblem(remove(low), HttpStatus.CONFLICT, "entry-is-low");
    order(low, 8);
    assertProblem(remove(low), HttpStatus.CONFLICT, "entry-is-ordered");
    var done = addText("Tea").body();
    patch(member, address(done), json("{'version': 0, 'status': 'DONE'}"));
    assertProblem(remove(done), HttpStatus.CONFLICT, "entry-is-done");
  }

  @Test
  void entriesOfOtherHouseholdsAreNotThere() {
    var other = newHousehold(member);
    var foreign = idOf(api.add(path(other, LIST), member, json("{'text': 'Tea'}")));
    for (var id : List.of(foreign, UUID.randomUUID())) {
      var address = LIST + "/" + id;
      var order = json("{'version': 0, 'status': 'ORDERED'}");
      assertProblem(get(member, address), HttpStatus.NOT_FOUND, "entry-not-found");
      assertProblem(patch(member, address, order), HttpStatus.NOT_FOUND, "entry-not-found");
      assertProblem(delete(member, address), HttpStatus.NOT_FOUND, "entry-not-found");
    }
  }

  @Test
  void whatAPersonAddedStaysUntilAPersonRemovesIt() {
    var item = newItem("{'name': 'Milk', 'amount': 2}");
    addItem(item);
    var used = idOf(use(member, item));
    assertThat(entry("Milk").get("removable").asBoolean()).isFalse();
    undo(member, used);
    assertThat(entry("Milk").get("addedBy").asString()).isEqualTo("The MEMBER");
    assertThat(remove(entry("Milk")).status()).isEqualTo(HttpStatus.NO_CONTENT);
  }

  @Test
  void addingWhatBecomesLowAtTheSameMomentAddsItOnce() throws Exception {
    for (var i = 0; i < 5; i++) {
      var item = newItem("{'name': 'Milk %d', 'amount': 2}".formatted(i));
      var both = TestApi.atOnce(() -> addItem(item), () -> use(admin, item));
      assertThat(both.get(0).status()).isIn(HttpStatus.CREATED, HttpStatus.CONFLICT);
      assertThat(both.get(1).status()).isEqualTo(HttpStatus.CREATED);
      assertThat(get(member, LIST).body()).hasSize(i + 1);
    }
  }

  @Test
  void showsOnePart() {
    addText("Candles");
    order(addText("Tea").body(), null);
    done(addText("Salt").body(), null);
    assertThat(texts(get(member, LIST), "name")).containsExactly("Candles", "Tea");
    assertThat(texts(get(member, LIST + "?status=TO_BUY"), "name")).containsExactly("Candles");
    assertThat(texts(get(member, LIST + "?status=ORDERED"), "name")).containsExactly("Tea");
    assertInvalid(get(member, LIST + "?status=DONE"), "invalid-entry", "status");
    assertProblem(get(member, LIST + "?status=LOST"), HttpStatus.BAD_REQUEST, "invalid-request");
  }

  private Answer addItem(UUID item) {
    return api.add(path(LIST), member, json("{'itemId': '%s'}".formatted(item)));
  }

  private Answer remove(JsonNode entry) {
    return delete(member, address(entry));
  }
}
