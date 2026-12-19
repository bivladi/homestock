package dev.homestock.households;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.DatabaseTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Rules the database keeps even when the application has a bug. */
@SpringBootTest
class HouseholdRepositoryIntegrationTest extends DatabaseTest {
  @Autowired JdbcClient jdbc;

  @Test
  void membershipNeedsAnExistingHouseholdAndUser() {
    var user = newUser();
    var household = newHousehold();

    assertThatThrownBy(() -> addMember(UUID.randomUUID(), user, "OWNER"))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() -> addMember(household, UUID.randomUUID(), "OWNER"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void roleIsOneOfTheFour() {
    var user = newUser();
    var household = newHousehold();

    assertThatThrownBy(() -> addMember(household, user, "KING"))
        .isInstanceOf(DataIntegrityViolationException.class);
    addMember(household, user, "VIEWER");
  }

  UUID newUser() {
    return jdbc.sql(
            "insert into app_user (issuer, subject, display_name) values ('test', ?, 'Test')"
                + " returning id")
        .param(UUID.randomUUID().toString())
        .query(UUID.class)
        .single();
  }

  UUID newHousehold() {
    return jdbc.sql(
            "insert into household (name, timezone, currency) values ('Home', 'UTC', 'EUR')"
                + " returning id")
        .query(UUID.class)
        .single();
  }

  void addMember(UUID household, UUID user, String role) {
    jdbc.sql("insert into membership (household_id, user_id, role) values (?, ?, ?)")
        .params(household, user, role)
        .update();
  }
}
