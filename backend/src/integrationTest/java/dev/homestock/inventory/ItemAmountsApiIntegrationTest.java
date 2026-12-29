package dev.homestock.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.TestApi.Answer;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;

/** Spec 2.3: correcting the amount of an item, and marking it as running low. */
class ItemAmountsApiIntegrationTest extends InventoryTest {
  @Autowired TransactionTemplate transaction;

  @Test
  void correctingRecordsTheDifferenceAndKeepsTheVersion() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var corrected = change(item, "{'version': 0, 'amount': 5}");
    assertThat(corrected.status()).isEqualTo(HttpStatus.OK);
    assertThat(corrected.body().get("amount").asInt()).isEqualTo(5);
    assertThat(corrected.body().get("version").asLong()).isZero();
    assertThat(change(item, "{'version': 0, 'amount': 5}").body()).isEqualTo(corrected.body());

    assertThat(get(viewer, "/items/" + item).body()).isEqualTo(corrected.body());
    assertThat(changesOf(item)).hasSize(2);
    assertThat(changesOf(item))
        .last()
        .isEqualTo(
            Map.of(
                "kind",
                "CORRECTED",
                "user_id",
                api.userId(member),
                "amount_difference",
                -3,
                "amount_after",
                5));
  }

  @Test
  void stopsAndStartsCounting() {
    var item = newItem("{'name': 'Milk', 'amount': 1}");
    var stopped = change(item, "{'version': 0, 'counted': false}").body();
    assertThat(stopped.has("amount")).isFalse();
    assertThat(stopped.get("low").asBoolean()).isFalse();
    assertThat(changesOf(item))
        .last()
        .satisfies(
            c -> assertThat(c).containsEntry("amount_difference", -1),
            c -> assertThat(c).containsEntry("counting", false),
            c -> assertThat(c).doesNotContainKey("amount_after"));

    // Stopping twice changes nothing.
    change(item, "{'version': 0, 'counted': false}");
    assertThat(changesOf(item)).hasSize(2);

    var started = change(item, "{'version': 0, 'counted': true, 'amount': 4}").body();
    assertThat(started.get("amount").asInt()).isEqualTo(4);
    assertThat(changesOf(item))
        .last()
        .satisfies(
            c -> assertThat(c).containsEntry("amount_difference", 4),
            c -> assertThat(c).containsEntry("counting", true));

    // It is counted already, so nothing is missing and nothing changes.
    assertThat(change(item, "{'version': 0, 'counted': true}").body()).isEqualTo(started);
    assertThat(changesOf(item)).hasSize(3);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "{'version': 0, 'amount': -1}",
        "{'version': 0, 'amount': 10000}",
        "{'version': 0, 'counted': false, 'amount': 3}",
        "{'version': 0, 'counted': true}",
      })
  void namesTheAmountWhenItIsWrong(String body) {
    var item = newItem("{'name': 'Olive oil'}");
    assertInvalid(change(item, body), "invalid-item", "amount");
    assertThat(changesOf(item)).hasSize(1);
  }

  @Test
  void marksAnItemWhateverItsAmount() {
    for (var body : List.of("{'name': 'Olive oil'}", "{'name': 'Milk', 'amount': 9}")) {
      var item = newItem(body);
      var marked = change(item, "{'version': 0, 'runningLow': true}").body();
      assertThat(marked.get("runningLow").asBoolean()).isTrue();
      assertThat(marked.get("low").asBoolean()).isTrue();
      assertThat(marked.get("version").asLong()).isEqualTo(1);

      change(item, "{'version': 1, 'runningLow': true}");
      assertThat(changesOf(item)).hasSize(2).last().extracting("running_low").isEqualTo(true);

      var unmarked = change(item, "{'version': 1, 'runningLow': false}").body();
      assertThat(unmarked.get("low").asBoolean()).isFalse();
      assertThat(changesOf(item)).hasSize(3).last().extracting("running_low").isEqualTo(false);
    }
  }

  @Test
  void changesEverythingOrNothing() {
    newItem("{'name': 'Tea'}");
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var before = get(member, "/items/" + item).body();
    var refused = change(item, "{'version': 0, 'name': 'tea', 'amount': 5, 'runningLow': true}");
    assertProblem(refused, HttpStatus.CONFLICT, "name-taken");
    assertThat(get(member, "/items/" + item).body()).isEqualTo(before);
    assertThat(changesOf(item)).hasSize(1);

    var all =
        change(item, "{'version': 0, 'name': 'Oat milk', 'amount': 5, 'runningLow': true}").body();
    assertThat(all.get("name").asString()).isEqualTo("Oat milk");
    assertThat(all.get("version").asLong()).isEqualTo(1);
    assertThat(changesOf(item))
        .extracting(c -> c.get("kind"))
        .containsExactly("ADDED", "CORRECTED", "RUNNING_LOW");
  }

  @Test
  void anOutdatedVersionCorrectsNothing() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    change(item, "{'version': 0, 'minimum': 3}");
    assertProblem(
        change(item, "{'version': 0, 'amount': 5}"), HttpStatus.CONFLICT, "version-conflict");
  }

  @Test
  void aNewNameDoesNotBringBackTheOldAmount() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var renamed =
        whileSomebodyLowers(item, () -> change(item, "{'version': 0, 'name': 'Oat milk'}"));
    assertThat(renamed.status()).isEqualTo(HttpStatus.OK);
    var now = get(member, "/items/" + item).body();
    assertThat(now).isEqualTo(renamed.body());
    assertThat(now.get("name").asString()).isEqualTo("Oat milk");
    assertThat(now.get("amount").asInt()).isEqualTo(7);
  }

  @Test
  void removingRecordsTheAmountThatWasLeft() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var removed = whileSomebodyLowers(item, () -> delete(member, "/items/" + item));
    assertThat(removed.status()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(changesOf(item)).last().extracting("amount_after").isEqualTo(7);
  }

  /** The request starts while another transaction has used one and is not done yet. */
  private Answer whileSomebodyLowers(UUID item, Supplier<Answer> request) {
    var running =
        transaction.execute(t -> {
          jdbc.sql("update item set amount = amount - 1 where id = ?").param(item).update();
          var answer = CompletableFuture.supplyAsync(request);
          assertThat(answer).as("waits").failsWithin(Duration.ofSeconds(1));
          return answer;
        });
    return running.join();
  }

  /** The last line of defence, should Java have a bug. */
  @Test
  void theDatabaseRefusesASecondUndo() {
    var item = newItem("{'name': 'Milk', 'amount': 8}");
    var insert =
        """
        insert into item_change (item_id, household_id, kind, user_id, undoes)
        select item_id, household_id, ?, user_id, id from item_change
        where item_id = ? and kind = 'ADDED'
        """;
    assertThatThrownBy(() -> jdbc.sql(insert).params("EATEN", item).update())
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThat(jdbc.sql(insert).params("UNDO", item).update()).isEqualTo(1);
    assertThatThrownBy(() -> jdbc.sql(insert).params("UNDO", item).update())
        .isInstanceOf(DuplicateKeyException.class);
  }

  private Answer change(UUID item, String body) {
    return patch(member, "/items/" + item, json(body));
  }
}
