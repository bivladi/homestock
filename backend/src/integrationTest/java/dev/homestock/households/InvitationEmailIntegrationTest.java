package dev.homestock.households;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import dev.homestock.DatabaseTest;
import dev.homestock.TestApi;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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

/** Spec 3.6: the email of an invitation, and its retries. */
@SpringBootTest(
    webEnvironment = RANDOM_PORT,
    properties = {
      "homestock.invitations.retry-every=PT1S",
      "homestock.public-url=https://homestock.example",
      "homestock.mail-from=homestock@homestock.example",
      "spring.modulith.events.staleness.check-interval=PT1S",
    })
@ExtendWith(OutputCaptureExtension.class)
class InvitationEmailIntegrationTest extends DatabaseTest {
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
  UUID household;

  @BeforeEach
  void household() {
    owner = TestApi.newPerson("Olivia\r\nBcc: everyone@example.com");
    household = id(new TestApi(port).create(owner, "Zoë's flat"));
  }

  @Test
  void sendsOneEmailWithTheLink() throws Exception {
    var invitation = invite();

    awaitCompleted(invitation);
    var messages = mail.deliveredTo(email);
    assertThat(messages).hasSize(1);
    var message = messages.getFirst();
    assertThat(message.getFrom()).isEqualTo("homestock@homestock.example");
    // On one line: a line break in a name must not start a new header.
    assertThat(message.getSubject())
        .isEqualTo("Olivia Bcc: everyone@example.com invited you to Zoë's flat on Homestock");
    var token = FakeMailServer.token(message);
    assertThat(token).hasSize(43);
    assertThat(message.getText())
        .contains("Olivia", "\"Zoë's flat\"", "MEMBER")
        .contains("https://homestock.example/invitation#token=" + token + "\n");
    assertThat(storedHash(invitation)).isEqualTo(sha256(token));
  }

  @Test
  void retriesWithANewTokenAfterAFailure() throws Exception {
    mail.refuse(email);
    var invitation = invite();
    await().until(() -> !mail.refusedTo(email).isEmpty());
    assertThat(storedHash(invitation)).isNull();
    mail.acceptAgain(email);

    awaitCompleted(invitation);
    var delivered = mail.deliveredTo(email);
    assertThat(delivered).hasSize(1);
    var token = FakeMailServer.token(delivered.getFirst());
    assertThat(storedHash(invitation)).isEqualTo(sha256(token));
    assertThat(mail.refusedTo(email)).map(FakeMailServer::token).doesNotContain(token);
  }

  /** The app stopped while it sent the email. Nobody marked the delivery as failed. */
  @Test
  void anInterruptedDeliveryIsRetried() {
    var invitation = invite();
    awaitCompleted(invitation);

    jdbc.sql(
            """
            update event_publication
            set status = 'PROCESSING', completion_date = null,
              publication_date = now() - interval '6 minutes',
              last_resubmission_date = now() - interval '6 minutes'
            where serialized_event like ?
            """)
        .param("%" + invitation + "%")
        .update();

    await().atMost(Duration.ofSeconds(15)).until(() -> mail.deliveredTo(email).size() == 2);
  }

  @Test
  void aRevokedInvitationIsNotEmailed() {
    mail.refuse(email);
    var invitation = invite();
    await().until(() -> !mail.refusedTo(email).isEmpty());
    assertThat(
            new TestApi(port)
                .call(HttpMethod.DELETE, invitations() + "/" + invitation, owner, null)
                .status())
        .isEqualTo(HttpStatus.NO_CONTENT);
    mail.acceptAgain(email);

    awaitCompleted(invitation);
    assertThat(mail.deliveredTo(email)).isEmpty();
  }

  @Test
  void anInvitationOfADeletedHouseholdIsNotEmailed() {
    mail.refuse(email);
    var invitation = invite();
    await().until(() -> !mail.refusedTo(email).isEmpty());
    assertThat(
            new TestApi(port)
                .call(HttpMethod.DELETE, "/api/households/" + household, owner, null)
                .status())
        .isEqualTo(HttpStatus.NO_CONTENT);
    mail.acceptAgain(email);

    awaitCompleted(invitation);
    assertThat(mail.deliveredTo(email)).isEmpty();
  }

  @Test
  void anExpiredInvitationIsNotEmailed() {
    mail.refuse(email);
    var invitation = invite();
    await().until(() -> !mail.refusedTo(email).isEmpty());
    jdbc.sql("update invitation set expires_at = now() where id = ?").param(invitation).update();
    mail.acceptAgain(email);

    awaitCompleted(invitation);
    assertThat(mail.deliveredTo(email)).isEmpty();
  }

  @Test
  void logsNoTokenAndNoAddress(CapturedOutput output) {
    mail.refuse(email);
    var invitation = invite();
    await().until(() -> output.getAll().contains("Invitation " + invitation + " not emailed"));
    mail.acceptAgain(email);
    awaitCompleted(invitation);
    await().until(() -> output.getAll().contains("Invitation " + invitation + " emailed"));

    assertThat(output.getAll()).doesNotContain(email).doesNotContain("#token=");
    // Every retry fails while the mail server is down: a line each time, not a stack trace.
    assertThat(output.getAll()).doesNotContain("\tat dev.homestock");
    for (var message : List.of(mail.refusedTo(email), mail.deliveredTo(email))) {
      assertThat(output.getAll()).doesNotContain(FakeMailServer.token(message.getFirst()));
    }
  }

  /**
   * Mistyped addresses are refused until their invitations expire. Others must not wait for them.
   */
  @Test
  void refusedAddressesDoNotHoldUpTheRetriesOfOthers() {
    var mistyped = addresses(8);
    mistyped.forEach(mail::refuse);
    try {
      mistyped.forEach(this::invite);
      mail.refuse(email);
      var invitation = invite();
      await().until(() -> !mail.refusedTo(email).isEmpty());

      mail.acceptAgain(email);

      awaitCompleted(invitation);
      assertThat(mail.deliveredTo(email)).hasSize(1);
    } finally {
      mistyped.forEach(mail::acceptAgain);
    }
  }

  /** Each email being sent keeps a database connection, and there are ten for the whole app. */
  @Test
  void aMailServerThatHangsLeavesTheAppUsable() {
    var addresses = addresses(15);
    addresses.forEach(mail::hang);
    try {
      assertTimeoutPreemptively(Duration.ofSeconds(10), () -> addresses.forEach(this::invite));

      await().until(() -> mail.waiting() > 0);
      await().during(Duration.ofSeconds(2)).until(() -> mail.waiting() <= 3);
    } finally {
      addresses.forEach(mail::answerAgain);
    }
    await()
        .atMost(Duration.ofSeconds(10))
        .until(() -> addresses.stream().allMatch(a -> mail.deliveredTo(a).size() == 1));
  }

  @Test
  void revokingDoesNotWaitForTheMailServer() {
    mail.hang(email);
    try {
      var invitation = invite();
      await().until(() -> mail.waiting() == 1);

      var answer =
          assertTimeoutPreemptively(
              Duration.ofSeconds(5),
              () ->
                  new TestApi(port)
                      .call(HttpMethod.DELETE, invitations() + "/" + invitation, owner, null));

      assertThat(answer.status()).isEqualTo(HttpStatus.NO_CONTENT);
    } finally {
      mail.answerAgain(email);
    }
  }

  private static List<String> addresses(int count) {
    return Stream.generate(() -> "p-" + UUID.randomUUID() + "@example.com").limit(count).toList();
  }

  private UUID invite() {
    return invite(email);
  }

  private UUID invite(String email) {
    var body = TestApi.JSON.createObjectNode().put("email", email).put("role", "MEMBER");
    var answer = new TestApi(port).call(HttpMethod.POST, invitations(), owner, body.toString());
    assertThat(answer.status()).isEqualTo(HttpStatus.CREATED);
    return id(answer);
  }

  private String invitations() {
    return "/api/households/" + household + "/invitations";
  }

  private static UUID id(TestApi.Answer answer) {
    return UUID.fromString(answer.body().get("id").asString());
  }

  private void awaitCompleted(UUID invitation) {
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(
                    jdbc.sql("select status from event_publication where serialized_event like ?")
                        .param("%" + invitation + "%")
                        .query(String.class)
                        .list())
                .containsExactly("COMPLETED"));
  }

  private byte[] storedHash(UUID invitation) {
    return jdbc.sql("select token_hash from invitation where id = ?")
        .param(invitation)
        .query((row, number) -> row.getBytes("token_hash"))
        .list()
        .getFirst();
  }

  private static byte[] sha256(String token) throws Exception {
    return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
  }
}
