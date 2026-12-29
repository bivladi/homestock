package dev.homestock.inventory;

import static dev.homestock.TestApi.withoutInstance;
import static org.assertj.core.api.Assertions.assertThat;

import dev.homestock.TestApi;
import dev.homestock.TestApi.Answer;
import dev.homestock.households.application.port.in.HouseholdAccess;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/** Spec 2.3, 2.5 and 3.4: using items, undoing changes, and the activity of a household. */
class ChangesApiIntegrationTest extends InventoryTest {
  @Autowired TransactionTemplate transaction;
  @Autowired HouseholdAccess access;

  @Test
  void aViewerSeesTheActivityAndChangesNothing() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var used = use(member, item);
    assertThat(get(viewer, "/changes").body().get("changes")).hasSize(2);
    assertThat(get(viewer, "/changes/" + idOf(used)).body()).isEqualTo(used.body());
    assertProblem(use(viewer, item), HttpStatus.FORBIDDEN, "not-allowed");
    assertProblem(undo(viewer, idOf(used)), HttpStatus.FORBIDDEN, "not-allowed");
    assertThat(amountOf(item)).isEqualTo(7);
  }

  @Test
  void aStrangerLearnsNothing() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var used = idOf(use(member, item));
    List<Function<UUID, Answer>> calls =
        List.of(
            id -> api.call(HttpMethod.GET, path(id, "/changes"), stranger, null),
            id -> api.call(HttpMethod.GET, path(id, "/changes/" + used), stranger, null),
            id -> api.add(path(id, "/changes"), stranger, using(item)),
            id -> api.add(path(id, "/changes"), stranger, undoing(used)));
    for (var call : calls) {
      var here = call.apply(household);
      var nowhere = call.apply(UUID.randomUUID());
      assertProblem(here, HttpStatus.NOT_FOUND, "household-not-found");
      assertThat(withoutInstance(here.body())).isEqualTo(withoutInstance(nowhere.body()));
    }
  }

  @Test
  void needsATokenAndAKey() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    assertThat(api.call(HttpMethod.GET, path("/changes"), null, null).status())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(use(null, item).status()).isEqualTo(HttpStatus.UNAUTHORIZED);
    assertProblem(
        api.add(path("/changes"), member, using(item), null),
        HttpStatus.BAD_REQUEST,
        "invalid-request");
    assertThat(amountOf(item)).isEqualTo(8);
  }

  @Test
  void usingOneTakesOneAway() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var used = use(member, item);
    assertThat(used.status()).isEqualTo(HttpStatus.CREATED);
    assertThat(used.location()).isEqualTo(path("/changes/" + idOf(used)));
    assertThat(used.body().get("type").asString()).isEqualTo("USED");
    assertThat(used.body().get("itemId").asString()).isEqualTo(item.toString());
    assertThat(used.body().get("itemName").asString()).isEqualTo("Milk");
    assertThat(used.body().get("userName").asString()).isEqualTo("The MEMBER");
    assertThat(used.body().get("amountDifference").asInt()).isEqualTo(-1);
    assertThat(used.body().get("amountAfter").asInt()).isEqualTo(7);
    assertThat(used.body().has("counting")).isFalse();
    assertThat(used.body().get("undoable").asBoolean()).isTrue();

    var now = get(member, "/items/" + item).body();
    assertThat(now.get("amount").asInt()).isEqualTo(7);
    assertThat(now.get("version").asLong()).isZero();
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "itemId   | {'type': 'USED'}",
        "quantity | {'type': 'USED', 'itemId': '%s', 'quantity': 0}",
        "quantity | {'type': 'USED', 'itemId': '%s', 'quantity': 10000}",
        "changeId | {'type': 'UNDO'}",
      })
  void namesTheFieldThatIsWrong(String field, String body) {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var answer = api.add(path("/changes"), member, json(body.formatted(item)));
    assertInvalid(answer, "invalid-change", field);
  }

  @Test
  void peopleCannotAddOtherKindsOfChanges() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var body = json("{'type': 'CORRECTED', 'itemId': '%s'}".formatted(item));
    assertProblem(
        api.add(path("/changes"), member, body), HttpStatus.BAD_REQUEST, "invalid-request");
  }

  @Test
  void onlyWhatIsThereCanBeUsed() {
    var milk = newItem("{'name': 'Milk', 'amount': 0}");
    assertProblem(use(member, milk), HttpStatus.CONFLICT, "none-left");
    var oil = newItem("{'name': 'Olive oil'}");
    assertProblem(use(member, oil), HttpStatus.CONFLICT, "not-counted");

    var removed = newItem("{'name': 'Tea', 'amount': 3}");
    delete(member, "/items/" + removed);
    var other = newHousehold(member);
    var foreign =
        idOf(api.add(path(other, "/items"), member, json("{'name': 'Salt', 'amount': 3}")));
    for (var item : List.of(removed, foreign, UUID.randomUUID())) {
      assertProblem(use(member, item), HttpStatus.NOT_FOUND, "item-not-found");
    }
  }

  @Test
  void twoPeopleCannotUseTheLastOneTwice() throws Exception {
    var item = newItem("{'name': 'Milk', 'amount': 1}");
    var both = TestApi.atOnce(() -> use(member, item), () -> use(admin, item));
    assertThat(both)
        .extracting(Answer::status)
        .containsExactlyInAnyOrder(HttpStatus.CREATED, HttpStatus.CONFLICT);
    assertThat(amountOf(item)).isZero();
  }

  @Test
  void twoPeopleWhoTapAtOnceBothCount() throws Exception {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var both = TestApi.atOnce(() -> use(member, item), () -> use(admin, item));
    assertThat(both).extracting(Answer::status).containsOnly(HttpStatus.CREATED);
    assertThat(amountOf(item)).isEqualTo(6);
  }

  /**
   * A change refers to its household, so storing it needs a lock that goes together with the one
   * that a rename holds. Otherwise both would wait for each other.
   */
  @Test
  void aTapDoesNotWaitForSomebodyWhoChangesTheHousehold() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var user = api.userId(admin);
    transaction.executeWithoutResult(t -> {
      access.requireMayChangeItems(user, household);
      assertThat(CompletableFuture.supplyAsync(() -> use(member, item)))
          .succeedsWithin(Duration.ofSeconds(10))
          .extracting(Answer::status)
          .isEqualTo(HttpStatus.CREATED);
    });
  }

  @Test
  void theSameTapCountsOnce() throws Exception {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var key = UUID.randomUUID().toString();
    var both =
        TestApi.atOnce(
            () -> api.add(path("/changes"), member, using(item), key),
            () -> api.add(path("/changes"), member, using(item), key));
    assertThat(both).extracting(Answer::status).containsOnly(HttpStatus.CREATED);
    assertThat(both.get(0).body()).isEqualTo(both.get(1).body());
    assertThat(amountOf(item)).isEqualTo(7);

    // Even when it comes again after the item is gone.
    delete(member, "/items/" + item);
    var later = api.add(path("/changes"), member, using(item), key);
    assertThat(later.status()).isEqualTo(HttpStatus.CREATED);
    assertThat(idOf(later)).isEqualTo(idOf(both.get(0)));
  }

  @Test
  void anyoneMayUndoWhatSomeoneElseDid() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var used = idOf(use(member, item));
    var undone = undo(admin, used);
    assertThat(undone.status()).isEqualTo(HttpStatus.CREATED);
    assertThat(undone.body().get("type").asString()).isEqualTo("UNDO");
    assertThat(undone.body().get("undoes").asString()).isEqualTo(used.toString());
    assertThat(undone.body().get("amountAfter").asInt()).isEqualTo(8);
    assertThat(undone.body().get("undoable").asBoolean()).isFalse();
    assertThat(amountOf(item)).isEqualTo(8);

    var first = get(member, "/changes/" + used).body();
    assertThat(first.get("undone").asBoolean()).isTrue();
    assertThat(first.get("undoable").asBoolean()).isFalse();
    assertProblem(undo(member, used), HttpStatus.CONFLICT, "already-undone");
    assertProblem(undo(member, idOf(undone)), HttpStatus.CONFLICT, "cannot-undo");
    var added = idOf(get(member, "/changes").body().get("changes").get(2));
    assertProblem(undo(member, added), HttpStatus.CONFLICT, "cannot-undo");
  }

  @Test
  void aChangeIsUndoneOnce() throws Exception {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var used = idOf(use(member, item));
    var both = TestApi.atOnce(() -> undo(member, used), () -> undo(admin, used));
    assertThat(both)
        .extracting(Answer::status)
        .containsExactlyInAnyOrder(HttpStatus.CREATED, HttpStatus.CONFLICT);
    assertThat(amountOf(item)).isEqualTo(8);

    // The same tap again is not a second one.
    var again = idOf(use(member, item));
    var key = UUID.randomUUID().toString();
    var first = api.add(path("/changes"), member, undoing(again), key);
    var second = api.add(path("/changes"), member, undoing(again), key);
    assertThat(second.status()).isEqualTo(HttpStatus.CREATED);
    assertThat(second.body()).isEqualTo(first.body());
  }

  @Test
  void undoesTheMark() {
    var item = newItem("{'name': 'Olive oil'}");
    patch(member, "/items/" + item, json("{'version': 0, 'runningLow': true}"));
    var marked = idOf(newest());
    var undone = undo(member, marked).body();
    assertThat(undone.get("runningLow").asBoolean()).isFalse();
    assertThat(undone.has("amountAfter")).isFalse();
    var now = get(member, "/items/" + item).body();
    assertThat(now.get("low").asBoolean()).isFalse();
    assertThat(now.get("version").asLong()).isEqualTo(2);
  }

  @Test
  void aChangeThatIsNotThereCannotBeUndone() {
    var other = newHousehold(member);
    var item = idOf(api.add(path(other, "/items"), member, json("{'name': 'Tea', 'amount': 3}")));
    var foreign = idOf(api.add(path(other, "/changes"), member, using(item)));
    for (var change : List.of(foreign, UUID.randomUUID())) {
      assertProblem(undo(member, change), HttpStatus.NOT_FOUND, "change-not-found");
      assertProblem(get(member, "/changes/" + change), HttpStatus.NOT_FOUND, "change-not-found");
    }

    var gone = newItem("{'name': 'Milk', 'amount': 8}");
    var used = idOf(use(member, gone));
    delete(member, "/items/" + gone);
    assertProblem(undo(member, used), HttpStatus.NOT_FOUND, "item-not-found");
  }

  @Test
  void theAmountIsAlwaysTheSumOfItsChanges() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var address = "/items/" + item;
    var used = idOf(use(member, item));
    assertSum(item);
    patch(member, address, json("{'version': 0, 'amount': 3}"));
    var corrected = idOf(newest());
    assertSum(item);
    undo(member, used);
    assertSum(item);
    patch(member, address, json("{'version': 0, 'counted': false}"));
    var stopped = idOf(newest());
    assertSum(item);
    undo(member, stopped);
    assertThat(amountOf(item)).isEqualTo(4);
    assertSum(item);
    undo(member, corrected);
    assertThat(amountOf(item)).isEqualTo(8);
    assertSum(item);
    patch(member, address, json("{'version': 0, 'counted': false}"));
    patch(member, address, json("{'version': 0, 'amount': 5}"));
    var started = idOf(newest());
    use(member, item);
    assertSum(item);
    undo(member, started);
    assertThat(get(member, address).body().has("amount")).isFalse();
    assertSum(item);
  }

  private void assertSum(UUID item) {
    var agrees =
        jdbc.sql(
                """
                select coalesce(amount, 0) = (select coalesce(sum(amount_difference), 0)
                  from item_change where item_id = item.id)
                from item where id = ?
                """)
            .param(item)
            .query(Boolean.class)
            .single();
    assertThat(agrees).as("the amount is the sum of %s", changesOf(item)).isTrue();
  }

  @Test
  void showsFiftyAtATimeNewestFirst() {
    var milk = newItem("{'name': 'Milk', 'amount': 100}");
    for (var i = 0; i < 50; i++) {
      use(member, milk);
    }
    var page = get(member, "/changes").body();
    assertThat(page.get("changes")).hasSize(50);
    assertThat(page.get("more").asBoolean()).isTrue();
    assertThat(page.get("changes").valueStream().map(c -> c.get("amountAfter").asInt()))
        .startsWith(50, 51, 52)
        .endsWith(99);

    var last = page.get("changes").get(49).get("id").asString();
    var rest = get(member, "/changes?before=" + last).body();
    assertThat(rest.get("changes")).hasSize(1);
    assertThat(rest.get("changes").get(0).get("type").asString()).isEqualTo("ADDED");
    assertThat(rest.get("more").asBoolean()).isFalse();
  }

  @Test
  void showsWhatHappenedToOneItem() {
    var milk = newItem("{'name': 'Milk', 'amount': 8}");
    var tea = newItem("{'name': 'Tea', 'amount': 8}");
    use(member, tea);
    use(member, milk);
    var body = get(viewer, "/changes?itemId=" + milk).body();
    assertThat(body.get("changes").valueStream().map(c -> c.get("itemName").asString()))
        .containsExactly("Milk", "Milk");
    var none = get(viewer, "/changes?itemId=" + UUID.randomUUID());
    assertThat(none.status()).isEqualTo(HttpStatus.OK);
    assertThat(none.body().get("changes")).isEmpty();
  }

  /** "7 left" must never stand above "6 left", also when people tap at the same moment. */
  @Test
  void keepsTheOrderInWhichThingsHappened() throws Exception {
    var item = newItem("{'name': 'Milk', 'amount': 100}");
    for (var i = 0; i < 10; i++) {
      TestApi.atOnce(() -> use(member, item), () -> use(admin, item));
    }
    var after =
        get(member, "/changes")
            .body()
            .get("changes")
            .valueStream()
            .map(c -> c.get("amountAfter").asInt())
            .toList();
    assertThat(after).hasSize(21).isSorted();
  }

  @Test
  void namesWhatAndWhoIsGone() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var used = idOf(use(admin, item));
    patch(member, "/items/" + item, json("{'version': 0, 'name': 'Oat milk'}"));
    delete(owner, "/members/" + api.userId(admin));
    delete(member, "/items/" + item);

    var change = get(member, "/changes/" + used).body();
    assertThat(change.get("itemName").asString()).isEqualTo("Oat milk");
    assertThat(change.get("itemRemoved").asBoolean()).isTrue();
    assertThat(change.get("userName").asString()).isEqualTo("The ADMIN");
    assertThat(change.get("undoable").asBoolean()).isFalse();
    assertThat(get(admin, "/changes").status()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(newest().get("type").asString()).isEqualTo("REMOVED");
  }

  private JsonNode newest() {
    return get(member, "/changes").body().get("changes").get(0);
  }

  private static UUID idOf(JsonNode change) {
    return UUID.fromString(change.get("id").asString());
  }

  private int amountOf(UUID item) {
    return get(member, "/items/" + item).body().get("amount").asInt();
  }

  private Answer use(@Nullable String token, UUID item) {
    return api.add(path("/changes"), token, using(item));
  }

  private Answer undo(String token, UUID change) {
    return api.add(path("/changes"), token, undoing(change));
  }

  private static String using(UUID item) {
    return json("{'type': 'USED', 'itemId': '%s', 'quantity': 1}".formatted(item));
  }

  private static String undoing(UUID change) {
    return json("{'type': 'UNDO', 'changeId': '%s'}".formatted(change));
  }
}
