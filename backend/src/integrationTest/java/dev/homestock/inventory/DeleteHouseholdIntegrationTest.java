package dev.homestock.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import dev.homestock.TestApi;
import dev.homestock.TestApi.Answer;
import dev.homestock.households.domain.model.InvitationToken;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;

/** Spec 2.7. Here and not in households, because what is left would be left in this module. */
class DeleteHouseholdIntegrationTest extends InventoryTest {
  private static final int ROUNDS = 20;

  @Autowired TransactionTemplate transaction;

  // First who is refused.

  @Test
  void onlyAnOwnerDeletes() {
    for (var person : List.of(viewer, member, admin)) {
      assertProblem(deleteIt(person), HttpStatus.FORBIDDEN, "not-allowed");
    }
    var refused = deleteIt(stranger);
    assertProblem(refused, HttpStatus.NOT_FOUND, "household-not-found");
    var unknown = api.call(HttpMethod.DELETE, path(UUID.randomUUID(), ""), stranger, null);
    assertThat(TestApi.withoutInstance(refused.body()))
        .isEqualTo(TestApi.withoutInstance(unknown.body()));
    assertThat(deleteIt(null).status()).isEqualTo(HttpStatus.UNAUTHORIZED);

    assertThat(get(owner, "").status()).isEqualTo(HttpStatus.OK);
  }

  // Then what works.

  @Test
  void nothingIsLeft() {
    var items = fill();
    var before = rowsOf(household);
    assertThat(before.values()).as("every table is tried: %s", before).doesNotContain(0L);

    assertThat(deleteIt(owner).status()).isEqualTo(HttpStatus.NO_CONTENT);

    assertThat(rowsOf(household).values()).as("%s", rowsOf(household)).containsOnly(0L);
    assertThat(
            jdbc.sql("select count(*) from item_place where item_id in (:items)")
                .param("items", items)
                .query(Long.class)
                .single())
        .isZero();
    assertThat(
            jdbc.sql("select count(*) from household where id = ?")
                .param(household)
                .query(Long.class)
                .single())
        .isZero();
  }

  @Test
  void otherHouseholdsStay() {
    var deleted = household;
    household = newHousehold(owner);
    TestApi.join(jdbc, household, api.userId(member), "MEMBER");
    fill();
    var before = rowsOf(household);

    assertThat(api.call(HttpMethod.DELETE, path(deleted, ""), owner, null).status())
        .isEqualTo(HttpStatus.NO_CONTENT);

    assertThat(rowsOf(household)).isEqualTo(before);
  }

  @Test
  void itNeverExisted() {
    var item = newItem("{'name': 'Milk', 'amount': 1}");
    deleteIt(owner);

    for (var person : List.of(owner, admin, member, viewer)) {
      for (var rest : List.of("", "/items", "/items/" + item, "/shopping-list/entries")) {
        assertProblem(get(person, rest), HttpStatus.NOT_FOUND, "household-not-found");
      }
      assertThat(api.call(HttpMethod.GET, "/api/households", person, null).body()).isEmpty();
    }
    assertProblem(use(member, item), HttpStatus.NOT_FOUND, "household-not-found");
    assertProblem(deleteIt(owner), HttpStatus.NOT_FOUND, "household-not-found");
  }

  @Test
  void itsInvitationIsNotValid() {
    var token = invitation("kim@example.com", "PENDING");
    deleteIt(owner);

    var kim = TestApi.newPerson("Kim", "kim@example.com");
    assertProblem(accept(kim, token), HttpStatus.NOT_FOUND, "invitation-not-valid");
  }

  /** A tap locks its item and not the household, so the deletion has to wait for the item. */
  @Test
  void waitsForATapThatIsRunning() throws Exception {
    var item = newItem("{'name': 'Milk', 'amount': 5}");
    var tapped = new CountDownLatch(1);
    var finish = new CountDownLatch(1);
    var tap =
        CompletableFuture.runAsync(() ->
            transaction.executeWithoutResult(status -> {
              jdbc.sql("select id from item where id = ? for no key update")
                  .param(item)
                  .query(UUID.class)
                  .single();
              tapped.countDown();
              await(finish);
              // Only now: the database looks at the household and the item once more.
              jdbc.sql(
                      """
                      insert into item_change (item_id, household_id, kind, user_id)
                      values (?, ?, 'USED', ?)
                      """)
                  .params(item, household, api.userId(member))
                  .update();
            }));
    await(tapped);
    var deletion = CompletableFuture.supplyAsync(() -> deleteIt(owner));
    Thread.sleep(500);
    assertThat(deletion).isNotDone();
    finish.countDown();

    tap.get(10, TimeUnit.SECONDS);
    assertThat(deletion.get(10, TimeUnit.SECONDS).status()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(rowsOf(household).values()).containsOnly(0L);
  }

  @Test
  void aTapAtTheSameMoment() throws Exception {
    for (var round = 0; round < ROUNDS; round++) {
      household = newHousehold(owner);
      TestApi.join(jdbc, household, api.userId(member), "MEMBER");
      var item = newItem("{'name': 'Milk', 'amount': 2}");

      var answers = TestApi.atOnce(() -> use(member, item), () -> deleteIt(owner));

      assertThat(answers.getFirst().status()).isIn(HttpStatus.CREATED, HttpStatus.NOT_FOUND);
      assertThat(answers.getLast().status()).isEqualTo(HttpStatus.NO_CONTENT);
      assertThat(rowsOf(household).values()).containsOnly(0L);
    }
  }

  @Test
  void someoneJoinsOrAddsAtTheSameMoment() throws Exception {
    for (var round = 0; round < ROUNDS; round++) {
      household = newHousehold(owner);
      TestApi.join(jdbc, household, api.userId(member), "MEMBER");
      var token = invitation("kim@example.com", "PENDING");
      var kim = TestApi.newPerson("Kim", "kim@example.com");
      var joins = round % 2 == 0;

      var answers =
          TestApi.atOnce(
              () -> joins ? accept(kim, token) : addText("Candles"), () -> deleteIt(owner));

      assertThat(answers.getFirst().status())
          .isIn(HttpStatus.OK, HttpStatus.CREATED, HttpStatus.NOT_FOUND);
      assertThat(answers.getLast().status()).isEqualTo(HttpStatus.NO_CONTENT);
      assertThat(rowsOf(household).values()).containsOnly(0L);
    }
  }

  @Test
  void aLargeHousehold() {
    // Another household has many entries, which must not slow this down.
    for (var filled : List.of(newHousehold(owner), household)) {
      jdbc.sql(
              """
              with items as (
                insert into item (household_id, name, amount, minimum)
                select :household, 'Item ' || n, 5, 2 from generate_series(1, 1000) n
                returning id
              ), entries as (
                insert into shopping_list_entry (household_id, item_id, status)
                select :household, id, 'DONE' from items, generate_series(1, :entries)
              )
              insert into item_change (item_id, household_id, kind, user_id)
              select id, :household, 'USED', :user from items, generate_series(1, 20)
              """)
          .param("household", filled)
          .param("entries", filled.equals(household) ? 20 : 300)
          .param("user", api.userId(owner))
          .update();
    }
    var start = Instant.now();

    assertThat(deleteIt(owner).status()).isEqualTo(HttpStatus.NO_CONTENT);

    assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofSeconds(5));
  }

  /**
   * Something in every table, and in every state.
   *
   * @return the items with a place
   */
  private List<UUID> fill() {
    invitation("kim-" + UUID.randomUUID() + "@example.com", "PENDING");
    invitation("lee-" + UUID.randomUUID() + "@example.com", "ACCEPTED");
    var place = newPlace("Kitchen");
    var milk = newItem("{'name': 'Milk', 'amount': 3, 'placeIds': ['%s']}".formatted(place));
    var tea = newItem("{'name': 'Tea', 'amount': 1, 'placeIds': ['%s']}".formatted(place));
    var salt = newItem("{'name': 'Salt', 'amount': 1}");
    use(member, milk);
    var used = idOf(use(member, milk));
    // Arrived and undone, bought, on its way, text, removed.
    idOf(order(entry("Milk"), 4));
    idOf(done(entry("Milk"), 4));
    idOf(undo(member, idOf(newest())));
    idOf(undo(member, used));
    idOf(done(entry("Tea"), 5));
    idOf(order(entry("Salt"), 2));
    idOf(addText("Candles"));
    idOf(patch(member, "/items/" + salt, json("{'version': 0, 'runningLow': true}")));
    delete(member, "/items/" + newItem("{'name': 'Old', 'amount': 0}"));
    return List.of(milk, tea);
  }

  /** How many rows each table has of a household. A new table is counted by itself. */
  private Map<String, Long> rowsOf(UUID id) {
    var tables =
        jdbc.sql(
                """
                select table_name from information_schema.columns
                where table_schema = 'core' and column_name = 'household_id'
                """)
            .query(String.class)
            .list();
    assertThat(tables)
        .contains(
            "membership", "invitation", "place", "item", "item_change", "shopping_list_entry");
    var rows = new TreeMap<String, Long>();
    for (var table : tables) {
      rows.put(
          table,
          jdbc.sql("select count(*) from " + table + " where household_id = ?")
              .param(id)
              .query(Long.class)
              .single());
    }
    return rows;
  }

  private String invitation(String email, String status) {
    var token = InvitationToken.create();
    jdbc.sql(
            """
            insert into invitation
              (household_id, email, role, token_hash, status, invited_by, expires_at)
            values (?, ?, 'MEMBER', ?, ?, ?, now() + interval '7 days')
            """)
        .params(household, email, token.hash(), status, api.userId(owner))
        .update();
    return token.value();
  }

  private Answer accept(String person, String token) {
    var body = TestApi.JSON.createObjectNode().put("token", token).toString();
    return api.call(HttpMethod.POST, "/api/invitations/accept", person, body);
  }

  private Answer deleteIt(@Nullable String person) {
    return delete(person, "");
  }

  private static void await(CountDownLatch latch) {
    try {
      assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
    } catch (InterruptedException e) {
      throw new IllegalStateException(e);
    }
  }
}
