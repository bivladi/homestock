package dev.homestock.households;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import dev.homestock.DatabaseTest;
import dev.homestock.TestApi;
import dev.homestock.TestApi.Answer;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.node.ObjectNode;

/** PATCH /api/households/{id}: spec 2.3, the row for changing a household's details. */
@SpringBootTest(webEnvironment = RANDOM_PORT)
class ChangeHouseholdIntegrationTest extends DatabaseTest {
  @LocalServerPort int port;
  @Autowired JdbcClient jdbc;

  final String owner = TestApi.newPerson("Olivia Owner");

  @ParameterizedTest
  @ValueSource(strings = {"VIEWER", "MEMBER"})
  void viewerAndMemberGet403(String role) {
    var id = household();
    var member = memberWith(role, id);

    var answer = patch(member, id, changes(0).put("name", "Mine now"));

    assertThat(answer.status()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(answer.body().get("code").asString()).isEqualTo("not-allowed");
    assertThat(read(owner, id).body().get("name").asString()).isEqualTo("Home");
  }

  @Test
  void nonMemberGets404LikeAnUnknownId() {
    var id = household();
    var stranger = TestApi.newPerson("Sam Stranger");

    var nonMember = patch(stranger, id, changes(0).put("name", "Mine now"));
    var unknown = patch(stranger, UUID.randomUUID().toString(), changes(0).put("name", "x"));

    assertThat(nonMember.status()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(TestApi.withoutInstance(nonMember.body()))
        .isEqualTo(TestApi.withoutInstance(unknown.body()));
  }

  @Test
  void callWithoutTokenGets401() {
    assertThat(patch(null, household(), changes(0)).status()).isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  @ParameterizedTest
  @ValueSource(strings = {"ADMIN", "OWNER"})
  void adminAndOwnerChangeDetails(String role) {
    var id = household();
    var caller = role.equals("OWNER") ? owner : memberWith(role, id);

    var answer =
        patch(
            caller,
            id,
            changes(0)
                .put("name", " Apartment ")
                .put("timezone", "America/New_York")
                .put("currency", "USD"));

    assertThat(answer.status()).isEqualTo(HttpStatus.OK);
    assertThat(answer.body().get("name").asString()).isEqualTo("Apartment");
    assertThat(answer.body().get("timezone").asString()).isEqualTo("America/New_York");
    assertThat(answer.body().get("currency").asString()).isEqualTo("USD");
    assertThat(answer.body().get("role").asString()).isEqualTo(role);
    var expected = (ObjectNode) answer.body().deepCopy();
    assertThat(read(owner, id).body()).isEqualTo(expected.put("role", "OWNER"));
  }

  @Test
  void versionGoesUpByOne() {
    var id = household();

    assertThat(patch(owner, id, changes(0).put("name", "A")).body().get("version").asLong())
        .isEqualTo(1);
    assertThat(patch(owner, id, changes(1).put("currency", "CHF")).body().get("version").asLong())
        .isEqualTo(2);
    assertThat(read(owner, id).body().get("name").asString()).isEqualTo("A");
  }

  @Test
  void staleVersionGets409AndChangesNothing() {
    var id = household();
    patch(owner, id, changes(0).put("name", "First"));

    var second = patch(owner, id, changes(0).put("name", "Second"));

    assertThat(second.status()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(second.body().get("code").asString()).isEqualTo("version-conflict");
    assertThat(read(owner, id).body().get("name").asString()).isEqualTo("First");
    assertThat(read(owner, id).body().get("version").asLong()).isEqualTo(1);
  }

  @Test
  void ofTwoChangesAtOnceOneGets409() throws Exception {
    try (var threads = Executors.newFixedThreadPool(2)) {
      for (var round = 0; round < 20; round++) {
        var id = household();
        var start = new CyclicBarrier(2);
        var answers =
            threads.invokeAll(
                List.<Callable<HttpStatusCode>>of(
                    () -> {
                      start.await();
                      return patch(owner, id, changes(0).put("name", "First")).status();
                    },
                    () -> {
                      start.await();
                      return patch(owner, id, changes(0).put("name", "Second")).status();
                    }));

        assertThat(List.of(answers.get(0).get(), answers.get(1).get()))
            .containsExactlyInAnyOrder(HttpStatus.OK, HttpStatus.CONFLICT);
        assertThat(read(owner, id).body().get("version").asLong()).isEqualTo(1);
      }
    }
  }

  @Test
  void emptyChangeKeepsTheVersion() {
    var id = household();

    var answer = patch(owner, id, changes(0));

    assertThat(answer.status()).isEqualTo(HttpStatus.OK);
    assertThat(answer.body().get("version").asLong()).isZero();
  }

  @Test
  void invalidTimezoneGives400WithField() {
    var id = household();

    var answer = patch(owner, id, changes(0).put("timezone", "Mars/Base"));

    assertThat(answer.status()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(answer.body().get("code").asString()).isEqualTo("invalid-household");
    assertThat(answer.body().get("field").asString()).isEqualTo("timezone");
    assertThat(read(owner, id).body().get("version").asLong()).isZero();
  }

  @Test
  void missingVersionGives400() {
    var answer = patch(owner, household(), TestApi.JSON.createObjectNode());

    assertThat(answer.status()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(answer.body().get("code").asString()).isEqualTo("invalid-request");
  }

  /** A new household named Home, owned by owner. */
  String household() {
    return api().create(owner, "Home").body().get("id").asString();
  }

  /** A new user with the given role in the household. Step 5 adds invitations for this. */
  String memberWith(String role, String householdId) {
    var token = TestApi.newPerson(role + " Person");
    jdbc.sql("insert into membership (household_id, user_id, role) values (?, ?, ?)")
        .params(UUID.fromString(householdId), api().userId(token), role)
        .update();
    return token;
  }

  static ObjectNode changes(long version) {
    return TestApi.JSON.createObjectNode().put("version", version);
  }

  Answer patch(@Nullable String token, String id, ObjectNode body) {
    return api().call(HttpMethod.PATCH, "/api/households/" + id, token, body.toString());
  }

  Answer read(String token, String id) {
    return api().call(HttpMethod.GET, "/api/households/" + id, token, null);
  }

  TestApi api() {
    return new TestApi(port);
  }
}
