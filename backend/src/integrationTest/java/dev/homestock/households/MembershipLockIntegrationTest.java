package dev.homestock.households;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import dev.homestock.DatabaseTest;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Spec 3.2: every membership change locks the household row first, so an owner always remains. */
@SpringBootTest(webEnvironment = RANDOM_PORT)
class MembershipLockIntegrationTest extends DatabaseTest {
  static final int ROUNDS = 20;

  @LocalServerPort int port;
  @Autowired JdbcClient jdbc;

  @Test
  void twoOwnersLeavingAtOnceLeaveOneOwner() throws Exception {
    for (var round = 0; round < ROUNDS; round++) {
      var household = twoOwners();

      var statuses =
          atOnce(
              () -> leave(household.first(), household.id(), household.firstId()),
              () -> leave(household.second(), household.id(), household.secondId()));

      assertThat(statuses).containsExactlyInAnyOrder(204, 409);
      assertThat(owners(household.id())).isEqualTo(1);
    }
  }

  @Test
  void twoOwnersRemovingEachOtherAtOnceLeaveOneOwner() throws Exception {
    for (var round = 0; round < ROUNDS; round++) {
      var household = twoOwners();

      var statuses =
          atOnce(
              () -> leave(household.first(), household.id(), household.secondId()),
              () -> leave(household.second(), household.id(), household.firstId()));

      // Whoever is second is no longer a member by then.
      assertThat(statuses).containsExactlyInAnyOrder(204, 404);
      assertThat(owners(household.id())).isEqualTo(1);
    }
  }

  record TwoOwners(UUID id, String first, UUID firstId, String second, UUID secondId) {}

  private TwoOwners twoOwners() {
    var api = new TestApi(port);
    var first = TestApi.newPerson("First Owner");
    var second = TestApi.newPerson("Second Owner");
    var id = UUID.fromString(api.create(first, "Home").body().get("id").asString());
    var secondId = api.userId(second);
    TestApi.join(jdbc, id, secondId, "OWNER");
    return new TwoOwners(id, first, api.userId(first), second, secondId);
  }

  private int leave(String token, UUID householdId, UUID userId) {
    return new TestApi(port)
        .call(
            HttpMethod.DELETE, "/api/households/" + householdId + "/members/" + userId, token, null)
        .status()
        .value();
  }

  private long owners(UUID householdId) {
    return jdbc.sql("select count(*) from membership where household_id = ? and role = 'OWNER'")
        .param(householdId)
        .query(Long.class)
        .single();
  }

  /** Runs both calls, released at the same moment, and returns their statuses. */
  private static List<Integer> atOnce(Supplier<Integer> a, Supplier<Integer> b) throws Exception {
    var barrier = new CyclicBarrier(2);
    try (var threads = Executors.newFixedThreadPool(2)) {
      var first =
          threads.submit(() -> {
            barrier.await();
            return a.get();
          });
      var second =
          threads.submit(() -> {
            barrier.await();
            return b.get();
          });
      return List.of(first.get(), second.get());
    }
  }
}
