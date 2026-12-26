package dev.homestock.households;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.DatabaseTest;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Rules for invitations that the database keeps even when the application has a bug. */
@SpringBootTest
class InvitationPersistenceIntegrationTest extends DatabaseTest {
  @Autowired JdbcClient jdbc;

  UUID household = UUID.randomUUID();
  UUID inviter = UUID.randomUUID();

  @BeforeEach
  void householdAndInviter() {
    jdbc.sql("insert into household (id, name, timezone, currency) values (?, 'H', 'UTC', 'EUR')")
        .param(household)
        .update();
    jdbc.sql("insert into app_user (id, issuer, subject, display_name) values (?, 'test', ?, 'T')")
        .params(inviter, inviter.toString())
        .update();
  }

  @Test
  void onePendingInvitationForEachAddress() {
    invite("kim@example.com", "MEMBER", "PENDING");

    assertThatThrownBy(() -> invite("kim@example.com", "VIEWER", "PENDING"))
        .isInstanceOf(DuplicateKeyException.class);
    invite("ben@example.com", "VIEWER", "PENDING");
  }

  @Test
  void aRevokedOrAcceptedOneDoesNotBlockANewOne() {
    invite("kim@example.com", "MEMBER", "REVOKED");
    invite("kim@example.com", "MEMBER", "ACCEPTED");
    invite("kim@example.com", "MEMBER", "PENDING");

    var count =
        jdbc.sql("select count(*) from invitation where household_id = ?")
            .param(household)
            .query(Long.class)
            .single();
    assertThat(count).isEqualTo(3);
  }

  @Test
  void roleAndStatusAreKnownOnes() {
    assertThatThrownBy(() -> invite("kim@example.com", "KING", "PENDING"))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> invite("kim@example.com", "MEMBER", "LOST"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  private void invite(String email, String role, String status) {
    jdbc.sql(
            """
            insert into invitation (household_id, email, role, status, invited_by, expires_at)
            values (?, ?, ?, ?, ?, now() + interval '7 days')
            """)
        .params(household, email, role, status, inviter)
        .update();
  }
}
