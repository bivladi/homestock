package dev.homestock.households;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import dev.homestock.DatabaseTest;
import dev.homestock.TestApi;
import dev.homestock.households.application.port.in.HouseholdAccess;
import dev.homestock.households.domain.exception.HouseholdNotFoundException;
import dev.homestock.households.domain.exception.NotAllowedException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/** What other modules ask before they show or change something of a household. */
@SpringBootTest(webEnvironment = RANDOM_PORT)
class HouseholdAccessIntegrationTest extends DatabaseTest {
  @LocalServerPort int port;
  @Autowired JdbcClient jdbc;
  @Autowired HouseholdAccess access;
  @Autowired TransactionTemplate transaction;

  UUID household;

  @BeforeEach
  void createHousehold() {
    var owner = TestApi.newPerson("Olga Owner");
    household =
        UUID.fromString(new TestApi(port).create(owner, "Home").body().get("id").asString());
  }

  @Test
  void aStrangerAndAnUnknownHouseholdLookTheSame() {
    var stranger = person();
    for (var id : new UUID[] {household, UUID.randomUUID()}) {
      assertThatThrownBy(() -> requireMember(stranger, id))
          .isInstanceOf(HouseholdNotFoundException.class);
      assertThatThrownBy(() -> requireMayChangeItems(stranger, id))
          .isInstanceOf(HouseholdNotFoundException.class);
      assertThatThrownBy(() -> requireMayChangeAmounts(stranger, id))
          .isInstanceOf(HouseholdNotFoundException.class);
    }
  }

  @Test
  void aViewerMayOnlyLook() {
    var viewer = member("VIEWER");
    assertThatCode(() -> requireMember(viewer, household)).doesNotThrowAnyException();
    assertThatThrownBy(() -> requireMayChangeItems(viewer, household))
        .isInstanceOf(NotAllowedException.class)
        .hasMessage("Your role does not allow changing items and places.");
    assertThatThrownBy(() -> requireMayChangeAmounts(viewer, household))
        .isInstanceOf(NotAllowedException.class)
        .hasMessage("Your role does not allow changing amounts and the shopping list.");
  }

  @ParameterizedTest
  @ValueSource(strings = {"MEMBER", "ADMIN", "OWNER"})
  void everyoneElseMayChangeItemsAndAmounts(String role) {
    var member = member(role);
    assertThatCode(() -> requireMember(member, household)).doesNotThrowAnyException();
    assertThatCode(() -> requireMayChangeItems(member, household)).doesNotThrowAnyException();
    assertThatCode(() -> requireMayChangeAmounts(member, household)).doesNotThrowAnyException();
  }

  /** The lock would be gone at once if the check had a transaction of its own. */
  @Test
  void needsTheTransactionOfItsCaller() {
    var member = member("MEMBER");
    assertThatThrownBy(() -> access.requireMayChangeItems(member, household))
        .isInstanceOf(IllegalTransactionStateException.class);
  }

  /** People who tap must not wait for somebody who edits another item. */
  @Test
  void changingAnAmountDoesNotWaitForTheLock() {
    var member = member("MEMBER");
    transaction.executeWithoutResult(t -> {
      access.requireMayChangeItems(member, household);
      assertThat(CompletableFuture.runAsync(() -> requireMayChangeAmounts(member, household)))
          .succeedsWithin(Duration.ofSeconds(10));
    });
  }

  private void requireMember(UUID user, UUID id) {
    transaction.executeWithoutResult(t -> access.requireMember(user, id));
  }

  private void requireMayChangeItems(UUID user, UUID id) {
    transaction.executeWithoutResult(t -> access.requireMayChangeItems(user, id));
  }

  private void requireMayChangeAmounts(UUID user, UUID id) {
    transaction.executeWithoutResult(t -> access.requireMayChangeAmounts(user, id));
  }

  private UUID person() {
    return new TestApi(port).userId(TestApi.newPerson("Pat Person"));
  }

  private UUID member(String role) {
    var user = person();
    TestApi.join(jdbc, household, user, role);
    return user;
  }
}
