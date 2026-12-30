package dev.homestock.households;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.DatabaseTest;
import dev.homestock.households.application.port.in.ManageHouseholds;
import dev.homestock.households.application.port.in.command.CreateHousehold;
import dev.homestock.households.application.port.out.HouseholdStore;
import dev.homestock.households.application.port.out.MembershipStore;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.IllegalTransactionStateException;

/** Rules the database and the persistence adapters keep even when the application has a bug. */
@SpringBootTest
class HouseholdPersistenceIntegrationTest extends DatabaseTest {
  @Autowired JdbcClient jdbc;
  @Autowired HouseholdStore households;
  @Autowired MembershipStore memberships;
  @Autowired ManageHouseholds manageHouseholds;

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

  /** Without this, a lock would end with its own statement and protect nothing. */
  @Test
  void storesRefuseToRunWithoutATransaction() {
    var household = newHousehold();

    assertThatThrownBy(() -> households.lock(household))
        .isInstanceOf(IllegalTransactionStateException.class);
    assertThatThrownBy(() -> memberships.roleOf(household, newUser()))
        .isInstanceOf(IllegalTransactionStateException.class);
  }

  @Test
  void aHouseholdWithoutAnOwnerIsNotKept() {
    var name = "Ownerless " + UUID.randomUUID();
    var household = new CreateHousehold(name, "UTC", "EUR");

    assertThatThrownBy(() -> manageHouseholds.create(UUID.randomUUID(), household))
        .isInstanceOf(DataIntegrityViolationException.class);

    var kept =
        jdbc.sql("select count(*) from household where name = ?")
            .param(name)
            .query(Long.class)
            .single();
    assertThat(kept).isZero();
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
