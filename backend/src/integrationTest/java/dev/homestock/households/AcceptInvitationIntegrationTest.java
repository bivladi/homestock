package dev.homestock.households;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import dev.homestock.DatabaseTest;
import dev.homestock.TestApi;
import dev.homestock.TestApi.Answer;
import dev.homestock.households.domain.model.InvitationToken;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;

/** /api/invitations/preview and /accept: spec 2.4, for the invited person. */
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
class AcceptInvitationIntegrationTest extends DatabaseTest {
  static final int ROUNDS = 20;

  enum Unusable {
    UNKNOWN,
    MALFORMED,
    EXPIRED,
    REVOKED,
    USED
  }

  record Sent(UUID id, String token) {}

  @TestConfiguration
  static class Mail {
    @Bean
    FakeMailServer mailServer() {
      return new FakeMailServer();
    }
  }

  @LocalServerPort int port;
  @Autowired JdbcClient jdbc;
  @Autowired FakeMailServer mail;

  String email = "kim-" + UUID.randomUUID() + "@example.com";
  String owner;
  UUID ownerId;
  UUID household;

  @BeforeEach
  void household() {
    owner = TestApi.newPerson("Olivia");
    ownerId = api().userId(owner);
    household = id(api().create(owner, "Apartment"));
  }

  // First who is refused.

  @ParameterizedTest
  @EnumSource
  void unknownMalformedExpiredRevokedAndUsedAreAllNotValid(Unusable kind) {
    var kim = TestApi.newPerson("Kim", email);
    var token =
        switch (kind) {
          case UNKNOWN -> InvitationToken.create().value();
          case MALFORMED -> "not a token";
          case EXPIRED -> invited("MEMBER", "PENDING", "0 seconds").token();
          case REVOKED -> invited("MEMBER", "REVOKED", "7 days").token();
          case USED -> invited("MEMBER", "ACCEPTED", "7 days").token();
        };

    for (var answer : List.of(preview(kim, token), accept(kim, token))) {
      assertThat(answer.status()).isEqualTo(HttpStatus.NOT_FOUND);
      // The same for all kinds, so the answer does not say which one it is.
      assertThat(TestApi.withoutInstance(answer.body()))
          .isEqualTo(
              TestApi.JSON.readTree(
                  """
                  {"title": "Not Found", "status": 404, "code": "invitation-not-valid",
                   "detail": "This invitation is no longer valid"}
                  """));
    }
    assertThat(roleOf(kim)).isNull();
  }

  @Test
  void anotherAccountGets403() {
    var sent = invited("MEMBER", "PENDING", "7 days");
    var ben = TestApi.newPerson("Ben", "ben@example.com");

    var answer = accept(ben, sent.token());

    assertWrongAccount(answer);
    assertThat(roleOf(ben)).isNull();
    assertThat(statusOf(sent)).isEqualTo("PENDING");
  }

  /** Anyone can type another person's address into a new account. */
  @ParameterizedTest
  @NullSource
  @ValueSource(booleans = false)
  void unverifiedEmailGets403(@Nullable Boolean verified) {
    var sent = invited("MEMBER", "PENDING", "7 days");
    var kim = TestApi.newPerson("Kim", email, verified);

    assertWrongAccount(accept(kim, sent.token()));
    assertThat(roleOf(kim)).isNull();
    assertThat(statusOf(sent)).isEqualTo("PENDING");
  }

  @Test
  void callsWithoutTokenGet401() {
    var body = body(InvitationToken.create().value());

    for (var path : List.of("/api/invitations/preview", "/api/invitations/accept")) {
      assertThat(api().call(HttpMethod.POST, path, null, body).status())
          .isEqualTo(HttpStatus.UNAUTHORIZED);
    }
  }

  // Then what works.

  @Test
  void previewShowsHouseholdRoleAndInviter() {
    var sent = invited("ADMIN", "PENDING", "7 days");

    // Also for another account, so the page can say which address was invited.
    var answer = preview(TestApi.newPerson("Ben", "ben@example.com"), sent.token());

    assertThat(answer.status()).isEqualTo(HttpStatus.OK);
    var expected =
        TestApi.JSON
            .createObjectNode()
            .put("householdName", "Apartment")
            .put("role", "ADMIN")
            .put("invitedBy", "Olivia")
            .put("email", email);
    assertThat(answer.body()).isEqualTo(expected);
    assertThat(statusOf(sent)).isEqualTo("PENDING");
  }

  /** From sending to the new member's list, with the token from the email. */
  @Test
  void acceptMakesTheInvitedAddressAMember(CapturedOutput output) {
    var body = TestApi.JSON.createObjectNode().put("email", email).put("role", "VIEWER");
    var invitations = "/api/households/" + household + "/invitations";
    api().call(HttpMethod.POST, invitations, owner, body.toString());
    await().until(() -> mail.deliveredTo(email).size() == 1);
    var token = FakeMailServer.token(mail.deliveredTo(email).getFirst());
    var kim = TestApi.newPerson("Kim", email.toUpperCase(java.util.Locale.ROOT));
    // The email is sent before its transaction ends.
    await().until(() -> preview(kim, token).status() == HttpStatus.OK);

    var answer = accept(kim, token);

    assertThat(answer.status()).isEqualTo(HttpStatus.OK);
    assertThat(answer.body().get("householdId").asString()).isEqualTo(household.toString());
    var list = api().call(HttpMethod.GET, "/api/households", kim, null).body();
    assertThat(list).hasSize(1);
    assertThat(list.get(0).get("role").asString()).isEqualTo("VIEWER");
    assertThat(api().call(HttpMethod.GET, invitations, owner, null).body()).isEmpty();
    assertThat(output.getAll())
        .contains("accepted by user " + api().userId(kim))
        .doesNotContain(token)
        .doesNotContainIgnoringCase(email);
  }

  @Test
  void acceptWorksOnce() {
    var sent = invited("MEMBER", "PENDING", "7 days");
    var kim = TestApi.newPerson("Kim", email);
    assertThat(accept(kim, sent.token()).status()).isEqualTo(HttpStatus.OK);
    assertThat(statusOf(sent)).isEqualTo("ACCEPTED");

    var again = accept(kim, sent.token());

    assertThat(again.body().get("code").asString()).isEqualTo("invitation-not-valid");
    assertThat(roleOf(kim)).isEqualTo("MEMBER");
  }

  @Test
  void inviterWhoLostTheRightDoesNotMatter() {
    var sent = invited("MEMBER", "PENDING", "7 days");
    jdbc.sql("update membership set role = 'VIEWER' where user_id = ?").param(ownerId).update();

    assertThat(accept(TestApi.newPerson("Kim", email), sent.token()).status())
        .isEqualTo(HttpStatus.OK);
  }

  @Test
  void alreadyAMemberKeepsTheirRole() {
    var sent = invited("VIEWER", "PENDING", "7 days");
    var kim = TestApi.newPerson("Kim", email);
    TestApi.join(jdbc, household, api().userId(kim), "ADMIN");

    assertThat(accept(kim, sent.token()).status()).isEqualTo(HttpStatus.OK);
    assertThat(roleOf(kim)).isEqualTo("ADMIN");
    assertThat(statusOf(sent)).isEqualTo("ACCEPTED");
  }

  /** The same link in two tabs. */
  @Test
  void twoAcceptsAtOnce() throws Exception {
    for (var round = 0; round < ROUNDS; round++) {
      email = "kim-" + UUID.randomUUID() + "@example.com";
      var sent = invited("MEMBER", "PENDING", "7 days");
      var kim = TestApi.newPerson("Kim", email);

      var answers =
          TestApi.atOnce(() -> accept(kim, sent.token()), () -> accept(kim, sent.token()));

      assertThat(answers)
          .extracting(Answer::status)
          .containsExactlyInAnyOrder(HttpStatus.OK, HttpStatus.NOT_FOUND);
      assertThat(roleOf(kim)).isEqualTo("MEMBER");
    }
  }

  @Test
  void acceptingAndRevokingAtOnceNeverDoesBoth() throws Exception {
    for (var round = 0; round < ROUNDS; round++) {
      email = "kim-" + UUID.randomUUID() + "@example.com";
      var sent = invited("MEMBER", "PENDING", "7 days");
      var kim = TestApi.newPerson("Kim", email);
      var path = "/api/households/" + household + "/invitations/" + sent.id();

      var statuses =
          TestApi.atOnce(
              () -> accept(kim, sent.token()).status(),
              () -> api().call(HttpMethod.DELETE, path, owner, null).status());

      if (statuses.getFirst() == HttpStatus.OK) {
        assertThat(statuses.getLast()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(statusOf(sent)).isEqualTo("ACCEPTED");
        assertThat(roleOf(kim)).isEqualTo("MEMBER");
      } else {
        assertThat(statuses).isEqualTo(Arrays.asList(HttpStatus.NOT_FOUND, HttpStatus.NO_CONTENT));
        assertThat(statusOf(sent)).isEqualTo("REVOKED");
        assertThat(roleOf(kim)).isNull();
      }
    }
  }

  private static void assertWrongAccount(Answer answer) {
    assertThat(answer.status()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(answer.body().get("code").asString()).isEqualTo("wrong-account");
  }

  /** An invitation in the database whose email has been sent. */
  private Sent invited(String role, String status, String validFor) {
    var token = InvitationToken.create();
    var id =
        jdbc.sql(
                """
                insert into invitation
                  (household_id, email, role, token_hash, status, invited_by, expires_at)
                values (?, ?, ?, ?, ?, ?, now() + cast(? as interval))
                returning id
                """)
            .params(household, email, role, token.hash(), status, ownerId, validFor)
            .query(UUID.class)
            .single();
    return new Sent(id, token.value());
  }

  private String statusOf(Sent invitation) {
    return jdbc.sql("select status from invitation where id = ?")
        .param(invitation.id())
        .query(String.class)
        .single();
  }

  private @Nullable String roleOf(String person) {
    return jdbc.sql("select role from membership where household_id = ? and user_id = ?")
        .params(household, api().userId(person))
        .query(String.class)
        .optional()
        .orElse(null);
  }

  private TestApi api() {
    return new TestApi(port);
  }

  private static UUID id(Answer answer) {
    return UUID.fromString(answer.body().get("id").asString());
  }

  private static String body(String token) {
    return TestApi.JSON.createObjectNode().put("token", token).toString();
  }

  private Answer preview(String person, String token) {
    return api().call(HttpMethod.POST, "/api/invitations/preview", person, body(token));
  }

  private Answer accept(String person, String token) {
    return api().call(HttpMethod.POST, "/api/invitations/accept", person, body(token));
  }
}
