package dev.homestock.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import dev.homestock.TestApi;
import dev.homestock.TestApi.Answer;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;

/** Spec 2.4: ordering, buying, arriving and putting back, and undoing it. */
class OrdersApiIntegrationTest extends InventoryTest {
  private static final String LIST = "/shopping-list/entries";

  @Test
  void anOrderArrives() {
    var item = newItem("{'name': 'Milk', 'amount': 1}");
    var ordered = order(entry("Milk"), 8).body();
    assertThat(ordered.get("status").asString()).isEqualTo("ORDERED");
    assertThat(ordered.get("quantity").asInt()).isEqualTo(8);
    assertThat(ordered.get("suggestedQuantity").asInt()).isEqualTo(8);
    assertThat(ordered.get("orderedBy").asString()).isEqualTo("The MEMBER");
    assertThat(Instant.parse(ordered.get("orderedAt").asString()))
        .isBetween(Instant.now().minus(Duration.ofMinutes(1)), Instant.now().plusSeconds(1));
    assertThat(ordered.get("removable").asBoolean()).isFalse();
    assertThat(amountOf(item)).isEqualTo(1);

    var arrived = done(ordered, 8);
    assertThat(arrived.status()).isEqualTo(HttpStatus.OK);
    assertThat(arrived.body().get("status").asString()).isEqualTo("DONE");
    assertThat(arrived.body().get("amount").asInt()).isEqualTo(9);
    assertThat(get(member, LIST).body()).isEmpty();
    assertThat(get(member, address(ordered)).body()).isEqualTo(arrived.body());

    var change = newest();
    assertThat(change.get("id")).isEqualTo(arrived.body().get("changeId"));
    assertThat(change.get("type").asString()).isEqualTo("ARRIVED");
    assertThat(change.get("userName").asString()).isEqualTo("The MEMBER");
    assertThat(change.get("amountDifference").asInt()).isEqualTo(8);
    assertThat(change.get("amountAfter").asInt()).isEqualTo(9);
    assertThat(change.has("runningLow")).isFalse();
    assertThat(change.get("undoable").asBoolean()).isTrue();
  }

  @Test
  void fewerArriveAndTheOrderIsFinished() {
    var item = newItem("{'name': 'Milk', 'amount': 1}");
    done(order(entry("Milk"), 8).body(), 6);
    assertThat(amountOf(item)).isEqualTo(7);
    assertThat(get(member, LIST).body()).isEmpty();
  }

  @Test
  void buyingNeedsNoOrderAndTakesTheMarkAway() {
    var item = newItem("{'name': 'Milk', 'amount': 5}");
    patch(member, "/items/" + item, json("{'version': 0, 'runningLow': true}"));
    done(entry("Milk"), 2);
    var now = get(member, "/items/" + item).body();
    assertThat(now.get("amount").asInt()).isEqualTo(7);
    assertThat(now.get("low").asBoolean()).isFalse();
    assertThat(newest().get("type").asString()).isEqualTo("BOUGHT");
    assertThat(newest().get("runningLow").asBoolean()).isFalse();

    undo(member, idOf(newest()));
    assertThat(get(member, "/items/" + item).body().get("runningLow").asBoolean()).isTrue();
    assertThat(entry("Milk").has("addedBy")).isFalse();
  }

  @Test
  void anOrderStaysWhenTheItemIsNoLongerLow() {
    var item = newItem("{'name': 'Milk', 'amount': 1}");
    order(entry("Milk"), 8);
    patch(member, "/items/" + item, json("{'version': 0, 'amount': 3}"));
    assertThat(entry("Milk").get("low").asBoolean()).isFalse();
    use(member, item);
    use(member, item);
    assertThat(get(member, LIST).body()).hasSize(1);
    assertThat(entry("Milk").get("status").asString()).isEqualTo("ORDERED");
  }

  @Test
  void putsBackAnOrderThatWillNotCome() {
    var item = newItem("{'name': 'Milk', 'amount': 1}");
    var back = putBack(order(entry("Milk"), 8).body()).body();
    assertThat(back.get("status").asString()).isEqualTo("TO_BUY");
    for (var missing : List.of("quantity", "orderedBy", "orderedAt", "addedBy")) {
      assertThat(back.has(missing)).as(missing).isFalse();
    }

    // No longer low: it stays, as if the person who put it back had added it.
    order(back, 8);
    patch(member, "/items/" + item, json("{'version': 0, 'amount': 5}"));
    var kept = putBack(entry("Milk")).body();
    assertThat(kept.get("addedBy").asString()).isEqualTo("The MEMBER");
    assertThat(kept.get("removable").asBoolean()).isTrue();
    use(member, item);
    assertThat(get(member, LIST).body()).hasSize(1);
    assertThat(delete(member, address(kept)).status()).isEqualTo(HttpStatus.NO_CONTENT);
  }

  @Test
  void anOrderCanGetAnotherNumber() {
    newItem("{'name': 'Milk', 'amount': 1}");
    var ordered = order(entry("Milk"), 8).body();
    var more =
        patch(admin, address(ordered), json("{'version': 1, 'status': 'ORDERED', 'quantity': 12}"));
    assertThat(more.body().get("quantity").asInt()).isEqualTo(12);
    assertThat(more.body().get("orderedBy").asString()).isEqualTo("The MEMBER");
    assertThat(more.body().get("orderedAt")).isEqualTo(ordered.get("orderedAt"));
  }

  @Test
  void puttingBackWhatIsToBuyChangesNothing() {
    newItem("{'name': 'Milk', 'amount': 1}");
    var entry = entry("Milk");
    assertThat(putBack(entry).body()).isEqualTo(entry);
  }

  @Test
  void whatIsDoneStaysDone() {
    newItem("{'name': 'Milk', 'amount': 1}");
    var bought = done(entry("Milk"), 8).body();
    for (var status : List.of("TO_BUY", "ORDERED", "DONE")) {
      assertProblem(set(bought, status, 8), HttpStatus.CONFLICT, "entry-is-done");
    }
  }

  @Test
  void anOutdatedVersionIsRefusedBeforeAnythingElse() {
    var item = newItem("{'name': 'Milk', 'amount': 1}");
    var before = entry("Milk");
    var ordered = order(before, 8).body();
    assertProblem(order(before, 0), HttpStatus.CONFLICT, "version-conflict");
    done(ordered, 8);
    assertProblem(done(ordered, 8), HttpStatus.CONFLICT, "version-conflict");
    assertThat(amountOf(item)).isEqualTo(9);
  }

  @Test
  void whatArrivesButIsStillLowIsToBuyAgain() {
    var item = newItem("{'name': 'Milk', 'amount': 1, 'minimum': 4}");
    var ordered = order(entry("Milk"), 1).body();
    var arrived = done(ordered, 1).body();
    assertThat(entry("Milk").get("status").asString()).isEqualTo("TO_BUY");
    assertThat(entry("Milk").get("id")).isNotEqualTo(ordered.get("id"));

    // The order comes back in place of the entry that the app added meanwhile.
    undo(admin, changeOf(arrived));
    assertThat(amountOf(item)).isEqualTo(1);
    assertThat(get(member, LIST).body()).hasSize(1);
    var again = entry("Milk");
    for (var same : List.of("id", "status", "quantity", "orderedBy", "orderedAt")) {
      assertThat(again.get(same)).as(same).isEqualTo(ordered.get(same));
    }
    // It can arrive once more.
    var second = done(again, 8).body();
    assertThat(amountOf(item)).isEqualTo(9);
    assertThat(second.get("changeId")).isEqualTo(newest().get("id"));
    assertThat(second.get("changeId")).isNotEqualTo(arrived.get("changeId"));
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void anOldOrderDoesNotPushOutANewEntry(boolean orderedAgain) {
    var item = newItem("{'name': 'Milk', 'amount': 1}");
    var arrived = done(order(entry("Milk"), 8).body(), 8).body();
    var added = api.add(path(LIST), member, json("{'itemId': '%s'}".formatted(item))).body();
    if (orderedAgain) {
      order(added, 5);
    }
    undo(member, changeOf(arrived));
    assertThat(amountOf(item)).isEqualTo(1);
    assertThat(get(member, LIST).body()).hasSize(1);
    assertThat(entry("Milk").get("id")).isEqualTo(added.get("id"));
    assertThat(get(member, address(arrived)).body().has("changeId")).isFalse();
  }

  @Test
  void undoingBoughtBringsBackWhatAPersonAdded() {
    var item = newItem("{'name': 'Milk', 'amount': 5}");
    var added = api.add(path(LIST), member, json("{'itemId': '%s'}".formatted(item))).body();
    undo(member, changeOf(done(added, 2).body()));
    assertThat(amountOf(item)).isEqualTo(5);
    assertThat(entry("Milk").get("id")).isEqualTo(added.get("id"));
    assertThat(entry("Milk").get("addedBy").asString()).isEqualTo("The MEMBER");
    // The change refers to it, and still it can go.
    assertThat(delete(member, address(added)).status()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(newest().get("type").asString()).isEqualTo("UNDO");
  }

  @Test
  void aTextNeedsNoNumberAndLeavesNoTrace() {
    var ordered = order(addText("Candles").body(), null).body();
    assertThat(ordered.has("quantity")).isFalse();
    assertThat(ordered.get("orderedBy").asString()).isEqualTo("The MEMBER");
    var arrived = done(ordered, 3).body();
    assertThat(arrived.get("status").asString()).isEqualTo("DONE");
    assertThat(arrived.has("changeId")).isFalse();
    assertThat(done(addText("Tea").body(), null).status()).isEqualTo(HttpStatus.OK);
    assertThat(get(member, "/changes").body().get("changes")).isEmpty();
  }

  @Test
  void whatIsNotCountedNeedsNoNumber() {
    var item = newItem("{'name': 'Olive oil'}");
    patch(member, "/items/" + item, json("{'version': 0, 'runningLow': true}"));
    done(order(entry("Olive oil"), null).body(), null);
    assertThat(get(member, "/items/" + item).body().get("low").asBoolean()).isFalse();
    assertThat(newest().get("type").asString()).isEqualTo("ARRIVED");
    assertThat(newest().has("amountAfter")).isFalse();
    undo(member, idOf(newest()));
    assertThat(entry("Olive oil").get("status").asString()).isEqualTo("ORDERED");
    assertThat(get(member, "/items/" + item).body().get("low").asBoolean()).isTrue();
  }

  @Test
  void theItemMayChangeBeforeTheOrderArrives() {
    var stopped = newItem("{'name': 'Milk', 'amount': 1}");
    var milk = order(entry("Milk"), 8).body();
    patch(member, "/items/" + stopped, json("{'version': 0, 'counted': false}"));
    assertThat(done(milk, 8).body().has("amount")).isFalse();

    var started = newItem("{'name': 'Oil'}");
    patch(member, "/items/" + started, json("{'version': 0, 'runningLow': true}"));
    var oil = order(entry("Oil"), null).body();
    patch(member, "/items/" + started, json("{'version': 1, 'name': 'Olive oil', 'amount': 1}"));
    assertInvalid(done(oil, null), "invalid-entry", "quantity");
    var arrived = done(oil, 2).body();
    assertThat(arrived.get("name").asString()).isEqualTo("Olive oil");
    assertThat(arrived.get("amount").asInt()).isEqualTo(3);

    var removed = newItem("{'name': 'Tea', 'amount': 1}");
    var tea = order(entry("Tea"), 8).body();
    delete(member, "/items/" + removed);
    assertProblem(done(tea, 8), HttpStatus.NOT_FOUND, "entry-not-found");
  }

  @ParameterizedTest
  @CsvSource({"ORDERED, 0", "ORDERED, 10000", "ORDERED,", "DONE, 0", "DONE, 9999", "DONE,"})
  void aCountedItemNeedsANumberThatFits(String status, @Nullable Integer quantity) {
    newItem("{'name': 'Milk', 'amount': 1}");
    var entry = entry("Milk");
    assertInvalid(set(entry, status, quantity), "invalid-entry", "quantity");
    assertThat(entry("Milk")).isEqualTo(entry);
    assertThat(newest().get("type").asString()).isEqualTo("ADDED");
  }

  @Test
  void twoPeopleOrderOnce() throws Exception {
    newItem("{'name': 'Milk', 'amount': 1}");
    var entry = entry("Milk");
    var body = json("{'version': 0, 'status': 'ORDERED', 'quantity': 8}");
    var both =
        TestApi.atOnce(
            () -> patch(member, address(entry), body), () -> patch(admin, address(entry), body));
    assertThat(both)
        .extracting(Answer::status)
        .containsExactlyInAnyOrder(HttpStatus.OK, HttpStatus.CONFLICT);
  }

  @Test
  void anOrderArrivesOnce() throws Exception {
    var item = newItem("{'name': 'Milk', 'amount': 1}");
    var ordered = order(entry("Milk"), 8).body();
    var both = TestApi.atOnce(() -> done(ordered, 8), () -> done(ordered, 8));
    assertThat(both)
        .extracting(Answer::status)
        .containsExactlyInAnyOrder(HttpStatus.OK, HttpStatus.CONFLICT);
    assertThat(amountOf(item)).isEqualTo(9);
    // The same for a text, which has no item to wait for.
    var text = addText("Candles").body();
    assertThat(TestApi.atOnce(() -> done(text, null), () -> done(text, null)))
        .extracting(Answer::status)
        .containsExactlyInAnyOrder(HttpStatus.OK, HttpStatus.CONFLICT);
  }

  /** The order of the locks is household, item, entry. Any other would end in a deadlock here. */
  @Test
  void everybodyCanBeBusyWithTheSameItem() throws Exception {
    var item = newItem("{'name': 'Milk', 'amount': 1}");
    for (var i = 0; i < 5; i++) {
      var ordered = order(entry("Milk"), 8).body();
      var name = json("{'version': %d, 'name': 'Milk %d'}".formatted(versionOf(item), i));
      var used = TestApi.atOnce(() -> done(ordered, 8), () -> use(admin, item));
      assertThat(used).allSatisfy(a -> assertThat(a.status().is2xxSuccessful()).isTrue());
      var renamed =
          TestApi.atOnce(
              () -> undo(member, changeOf(used.get(0).body())),
              () -> patch(admin, "/items/" + item, name));
      assertThat(renamed).allSatisfy(a -> assertThat(a.status().is2xxSuccessful()).isTrue());
      patch(
          member,
          "/items/" + item,
          json("{'version': %d, 'name': 'Milk', 'amount': 1}".formatted(versionOf(item))));
      putBack(entry("Milk"));
      assertThat(get(member, LIST).body()).hasSize(1);
      assertSum(item);
    }
  }

  @Test
  void theAmountIsAlwaysTheSumOfItsChanges() {
    var item = newItem("{'name': 'Milk', 'amount': 3, 'minimum': 4}");
    var bought = done(entry("Milk"), 2).body();
    assertSum(item);
    use(member, item);
    use(member, item);
    var arrived = done(order(entry("Milk"), 8).body(), 8).body();
    assertSum(item);
    undo(member, changeOf(bought));
    assertThat(amountOf(item)).isEqualTo(9);
    assertSum(item);
    undo(member, changeOf(arrived));
    assertThat(amountOf(item)).isEqualTo(1);
    assertSum(item);
  }

  @Test
  void whatWasUsedUpCannotBeUndone() {
    var item = newItem("{'name': 'Milk', 'amount': 0}");
    var bought = done(entry("Milk"), 2).body();
    use(member, item);
    assertProblem(undo(member, changeOf(bought)), HttpStatus.CONFLICT, "cannot-undo");
    assertThat(amountOf(item)).isEqualTo(1);
  }

  private long versionOf(UUID item) {
    return get(member, "/items/" + item).body().get("version").asLong();
  }

  private Answer putBack(JsonNode entry) {
    return set(entry, "TO_BUY", null);
  }

  private static UUID changeOf(JsonNode entry) {
    return UUID.fromString(entry.get("changeId").asString());
  }
}
