package dev.homestock.households;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import dev.homestock.DatabaseTest;
import dev.homestock.TestApi;
import dev.homestock.TestApi.Answer;
import dev.homestock.households.domain.model.InvitationCreated;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;

/** /api/households/{id}/invitations: spec 2.3 and 2.4, without the emails. */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@Import(InvitationsApiIntegrationTest.CreatedInvitations.class)
class InvitationsApiIntegrationTest extends DatabaseTest {
  enum Role {
    VIEWER,
    MEMBER,
    ADMIN,
    OWNER
  }

  record Person(String token, UUID id) {}

  @TestConfiguration
  static class CreatedInvitations {
    @Bean
    FakeMailServer mailServer() {
      return new FakeMailServer();
    }

    final Queue<UUID> ids = new ConcurrentLinkedQueue<>();

    @EventListener
    void created(InvitationCreated event) {
      ids.add(event.invitationId());
    }
  }

  @LocalServerPort int port;
  @Autowired JdbcClient jdbc;
  @Autowired CreatedInvitations created;

  /** Written out here, not taken from Permissions, so a wrong rule there cannot pass. */
  static boolean mayInviteAs(Role actor, Role role) {
    return actor == Role.OWNER
        || (actor == Role.ADMIN && (role == Role.MEMBER || role == Role.VIEWER));
  }

  // Permissions first: who is refused.

  @ParameterizedTest
  @EnumSource(names = {"VIEWER", "MEMBER"})
  void viewerAndMemberGet403(Role role) {
    var id = household(person("Olivia"));
    var caller = memberWith(role, id);
    var invitation = pendingInDatabase(id, "kim@example.com", "VIEWER", "7 days");

    assertNotAllowed(list(caller, id));
    assertNotAllowed(send(caller, id, "ben@example.com", "VIEWER"));
    assertNotAllowed(revoke(caller, id, invitation));
    assertThat(statusOf(invitation)).isEqualTo("PENDING");
  }

  @Test
  void nonMemberGets404LikeAnUnknownHousehold() {
    var id = household(person("Olivia"));
    var invitation = pendingInDatabase(id, "kim@example.com", "VIEWER", "7 days");
    var stranger = person("Sam");

    var nonMember = list(stranger, id);
    var unknown = list(stranger, UUID.randomUUID());

    assertThat(nonMember.status()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(TestApi.withoutInstance(nonMember.body()))
        .isEqualTo(TestApi.withoutInstance(unknown.body()));
    assertProblem(
        send(stranger, id, "ben@example.com", "VIEWER"),
        HttpStatus.NOT_FOUND,
        "household-not-found");
    assertProblem(revoke(stranger, id, invitation), HttpStatus.NOT_FOUND, "household-not-found");
    assertThat(statusOf(invitation)).isEqualTo("PENDING");
  }

  @Test
  void callsWithoutTokenGet401() {
    var id = household(person("Olivia"));

    assertThat(api().call(HttpMethod.GET, invitations(id), null, null).status())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(
            api()
                .call(HttpMethod.POST, invitations(id), null, body("k@example.com", "VIEWER"))
                .status())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  static List<Object[]> actorsAndRoles() {
    var cases = new ArrayList<Object[]>();
    for (var actor : List.of(Role.ADMIN, Role.OWNER)) {
      for (var role : Role.values()) {
        cases.add(new Object[] {actor, role});
      }
    }
    return cases;
  }

  @ParameterizedTest(name = "{0} invites as {1}")
  @MethodSource("actorsAndRoles")
  void invitesAsTheSpecSays(Role actorRole, Role role) {
    var id = household(person("Olivia"));
    var actor = memberWith(actorRole, id);

    var answer = send(actor, id, "kim@example.com", role.name());

    if (mayInviteAs(actorRole, role)) {
      assertThat(answer.status()).isEqualTo(HttpStatus.CREATED);
      assertThat(answer.body().get("role").asString()).isEqualTo(role.name());
      assertThat(emails(actor, id)).containsExactly("kim@example.com");
    } else {
      assertNotAllowed(answer);
      assertThat(emails(actor, id)).isEmpty();
    }
  }

  @ParameterizedTest(name = "{0} revokes an invitation as {1}")
  @MethodSource("actorsAndRoles")
  void revokesAsTheSpecSays(Role actorRole, Role role) {
    var id = household(person("Olivia"));
    var actor = memberWith(actorRole, id);
    var invitation = pendingInDatabase(id, "kim@example.com", role.name(), "7 days");

    var answer = revoke(actor, id, invitation);

    if (mayInviteAs(actorRole, role)) {
      assertThat(answer.status()).isEqualTo(HttpStatus.NO_CONTENT);
      assertThat(statusOf(invitation)).isEqualTo("REVOKED");
    } else {
      assertNotAllowed(answer);
      assertThat(statusOf(invitation)).isEqualTo("PENDING");
    }
  }

  /** Otherwise an admin could revoke an owner's invitation by sending a new one. */
  @Test
  void anAdminCannotReplaceAnInvitationTheyMayNotRevoke() {
    var id = household(person("Olivia"));
    var admin = memberWith(Role.ADMIN, id);
    var invitation = pendingInDatabase(id, "kim@example.com", "ADMIN", "7 days");

    assertNotAllowed(send(admin, id, "kim@example.com", "VIEWER"));
    assertThat(statusOf(invitation)).isEqualTo("PENDING");
  }

  // Then what works.

  @Test
  void showsWhatTheListNeeds() {
    var owner = person("Olivia");
    var id = household(owner);

    var sent = send(owner, id, " Kim@Example.com ", "MEMBER");

    assertThat(sent.body().get("email").asString()).isEqualTo("kim@example.com");
    assertThat(sent.body().get("invitedBy").asString()).isEqualTo("Olivia");
    assertThat(Instant.parse(sent.body().get("expiresAt").asString()))
        .isCloseTo(Instant.now().plus(Duration.ofDays(7)), within(1, ChronoUnit.MINUTES));
    assertThat(list(owner, id).body().get(0)).isEqualTo(sent.body());
  }

  @Test
  void listsTheNewestFirstAndOnlyUsableOnes() {
    var owner = person("Olivia");
    var id = household(owner);
    pendingInDatabase(id, "late@example.com", "VIEWER", "-1 seconds");
    send(owner, id, "first@example.com", "VIEWER");
    send(owner, id, "second@example.com", "VIEWER");

    assertThat(emails(owner, id)).containsExactly("second@example.com", "first@example.com");
  }

  @Test
  void aNewInvitationReplacesThePendingOne() {
    var owner = person("Olivia");
    var id = household(owner);
    var first = id(send(owner, id, "kim@example.com", "VIEWER"));

    var second = send(owner, id, "KIM@example.com", "MEMBER");

    assertThat(second.status()).isEqualTo(HttpStatus.CREATED);
    assertThat(statusOf(first)).isEqualTo("REVOKED");
    assertThat(list(owner, id).body()).hasSize(1);
    assertThat(list(owner, id).body().get(0)).isEqualTo(second.body());
  }

  @Test
  void anExpiredInvitationCanBeReplacedByAnyInviter() {
    var id = household(person("Olivia"));
    var admin = memberWith(Role.ADMIN, id);
    pendingInDatabase(id, "kim@example.com", "OWNER", "-1 seconds");

    assertThat(send(admin, id, "kim@example.com", "VIEWER").status()).isEqualTo(HttpStatus.CREATED);
  }

  @Test
  void twoInvitationsAtOnceToOneAddressLeaveOne() throws Exception {
    var owner = person("Olivia");
    var id = household(owner);
    for (var round = 0; round < 10; round++) {
      var statuses =
          TestApi.atOnce(
              () -> send(owner, id, "kim@example.com", "VIEWER").status(),
              () -> send(owner, id, "kim@example.com", "MEMBER").status());

      assertThat(statuses).containsExactly(HttpStatus.CREATED, HttpStatus.CREATED);
      assertThat(emails(owner, id)).containsExactly("kim@example.com");
    }
  }

  @Test
  void invitingAMemberGives409() {
    var owner = person("Olivia");
    var id = household(owner);
    var token = TestApi.newPerson("Ben", "Ben@Example.com");
    TestApi.join(jdbc, id, api().userId(token), "MEMBER");

    var answer = send(owner, id, "bEN@example.com", "VIEWER");

    assertProblem(answer, HttpStatus.CONFLICT, "already-member");
    // Being a member of another household does not matter.
    var other = household(owner);
    assertThat(send(owner, other, "ben@example.com", "VIEWER").status())
        .isEqualTo(HttpStatus.CREATED);
  }

  @Test
  void the21stPendingGives409() {
    var owner = person("Olivia");
    var id = household(owner);
    pendingInDatabase(id, "late@example.com", "VIEWER", "-1 seconds");
    for (var i = 1; i <= 19; i++) {
      pendingInDatabase(id, "kim" + i + "@example.com", "VIEWER", "7 days");
    }

    assertThat(send(owner, id, "kim20@example.com", "VIEWER").status())
        .isEqualTo(HttpStatus.CREATED);
    assertProblem(
        send(owner, id, "kim21@example.com", "VIEWER"),
        HttpStatus.CONFLICT,
        "too-many-invitations");
    // Replacing one adds none.
    assertThat(send(owner, id, "kim1@example.com", "MEMBER").status())
        .isEqualTo(HttpStatus.CREATED);
    assertThat(emails(owner, id)).hasSize(20);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "kim", "kim@localhost", "kim@example.com, ben@example.com"})
  void invalidEmailGives400WithField(String email) {
    var owner = person("Olivia");

    var answer = send(owner, household(owner), email, "VIEWER");

    assertProblem(answer, HttpStatus.BAD_REQUEST, "invalid-invitation");
    assertThat(answer.body().get("field").asString()).isEqualTo("email");
  }

  @Test
  void unknownRoleGives400() {
    var owner = person("Olivia");

    assertProblem(
        send(owner, household(owner), "kim@example.com", "KING"),
        HttpStatus.BAD_REQUEST,
        "invalid-request");
  }

  @Test
  void revokedInvitationLeavesTheList() {
    var owner = person("Olivia");
    var id = household(owner);
    var invitation = id(send(owner, id, "kim@example.com", "VIEWER"));

    assertThat(revoke(owner, id, invitation).status()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(emails(owner, id)).isEmpty();
    assertProblem(revoke(owner, id, invitation), HttpStatus.NOT_FOUND, "invitation-not-found");
  }

  @Test
  void revokingAnotherHouseholdsInvitationGives404() {
    var owner = person("Olivia");
    var other = household(person("Oscar"));
    var invitation = pendingInDatabase(other, "kim@example.com", "VIEWER", "7 days");

    var answer = revoke(owner, household(owner), invitation);

    assertProblem(answer, HttpStatus.NOT_FOUND, "invitation-not-found");
    assertThat(statusOf(invitation)).isEqualTo("PENDING");
  }

  @Test
  void sendingPublishesInvitationCreated() {
    var owner = person("Olivia");

    var invitation = id(send(owner, household(owner), "kim@example.com", "VIEWER"));

    assertThat(created.ids).contains(invitation);
  }

  private static void assertNotAllowed(Answer answer) {
    assertProblem(answer, HttpStatus.FORBIDDEN, "not-allowed");
  }

  private static void assertProblem(Answer answer, HttpStatus status, String code) {
    assertThat(answer.status()).isEqualTo(status);
    assertThat(answer.body().get("code").asString()).isEqualTo(code);
  }

  private TestApi api() {
    return new TestApi(port);
  }

  private Person person(String name) {
    var token = TestApi.newPerson(name);
    return new Person(token, api().userId(token));
  }

  private UUID household(Person owner) {
    return id(api().create(owner.token(), "Home"));
  }

  private Person memberWith(Role role, UUID householdId) {
    var person = person(role + " Person");
    TestApi.join(jdbc, householdId, person.id(), role.name());
    return person;
  }

  /** An invitation from the household's first owner that ends after the given time. */
  private UUID pendingInDatabase(UUID householdId, String email, String role, String validFor) {
    return jdbc.sql(
            """
            insert into invitation (household_id, email, role, invited_by, expires_at)
            select household_id, ?, ?, user_id, now() + cast(? as interval)
            from membership where household_id = ? and role = 'OWNER' order by joined_at limit 1
            returning id
            """)
        .params(email, role, validFor, householdId)
        .query(UUID.class)
        .single();
  }

  private String statusOf(UUID invitation) {
    return jdbc.sql("select status from invitation where id = ?")
        .param(invitation)
        .query(String.class)
        .single();
  }

  private List<String> emails(Person caller, UUID householdId) {
    return list(caller, householdId)
        .body()
        .valueStream()
        .map(i -> i.get("email").asString())
        .toList();
  }

  private static UUID id(Answer answer) {
    return UUID.fromString(answer.body().get("id").asString());
  }

  private static String invitations(UUID householdId) {
    return "/api/households/" + householdId + "/invitations";
  }

  private static String body(String email, String role) {
    return TestApi.JSON.createObjectNode().put("email", email).put("role", role).toString();
  }

  private Answer list(Person caller, UUID householdId) {
    return api().call(HttpMethod.GET, invitations(householdId), caller.token(), null);
  }

  private Answer send(Person caller, UUID householdId, String email, String role) {
    return api().call(HttpMethod.POST, invitations(householdId), caller.token(), body(email, role));
  }

  private Answer revoke(Person caller, UUID householdId, UUID invitation) {
    return api()
        .call(HttpMethod.DELETE, invitations(householdId) + "/" + invitation, caller.token(), null);
  }
}
