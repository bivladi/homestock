package dev.homestock.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import dev.homestock.DatabaseTest;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** What was low before there was a list is on it after the update. */
class ShoppingListMigrationIntegrationTest extends DatabaseTest {
  private static final String SCHEMA = "before_the_list";

  @Test
  void putsWhatIsLowOnTheList() {
    var url = POSTGRES.getJdbcUrl();
    var database =
        new DriverManagerDataSource(
            url + (url.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA,
            POSTGRES.getUsername(),
            POSTGRES.getPassword());
    FluentConfiguration flyway =
        Flyway.configure().dataSource(database).schemas(SCHEMA).createSchemas(true);
    flyway.target("7").load().migrate();
    var jdbc = JdbcClient.create(database);
    jdbc.sql("insert into household (name, timezone, currency) values ('Home', 'UTC', 'EUR')")
        .update();
    jdbc.sql(
            """
            insert into item (household_id, name, amount, minimum, running_low, removed_at)
            select h.id, v.name, v.amount, 2, v.marked, v.removed::timestamptz
            from household h, (values
              ('low', 1, false, null),
              ('marked', null, true, null),
              ('fine', 2, false, null),
              ('not counted', null, false, null),
              ('low and removed', 1, false, '2026-01-01')) as v (name, amount, marked, removed)
            """)
        .update();

    flyway.target("8").load().migrate();
    var listed =
        jdbc.sql(
                """
                select i.name from shopping_list_entry e join item i on i.id = e.item_id
                where e.status = 'TO_BUY' and e.added_by is null
                  and e.household_id = i.household_id
                """)
            .query(String.class)
            .list();
    assertThat(listed).containsExactlyInAnyOrder("low", "marked");
  }
}
