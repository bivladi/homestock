package dev.homestock.households.infrastructure;

import dev.homestock.households.domain.Household;
import dev.homestock.households.domain.HouseholdDetails;
import dev.homestock.households.domain.HouseholdRepository;
import dev.homestock.households.domain.HouseholdSummary;
import dev.homestock.households.domain.Role;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcHouseholdRepository implements HouseholdRepository {
  private final JdbcClient jdbc;

  JdbcHouseholdRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Household create(HouseholdDetails details, UUID ownerId) {
    var id =
        jdbc.sql(
                """
                insert into household (name, timezone, currency)
                values (:name, :timezone, :currency)
                returning id
                """)
            .param("name", details.name())
            .param("timezone", details.timezone())
            .param("currency", details.currency())
            .query(UUID.class)
            .single();
    jdbc.sql("insert into membership (household_id, user_id, role) values (?, ?, 'OWNER')")
        .params(id, ownerId)
        .update();
    return new Household(id, details.name(), details.timezone(), details.currency(), 0, Role.OWNER);
  }

  @Override
  public List<HouseholdSummary> listFor(UUID userId) {
    return jdbc.sql(
            """
            select h.id, h.name, m.role
            from household h join membership m on m.household_id = h.id
            where m.user_id = ?
            order by lower(h.name), h.id
            """)
        .param(userId)
        .query((row, number) ->
            new HouseholdSummary(
                row.getObject("id", UUID.class),
                row.getString("name"),
                Role.valueOf(row.getString("role"))))
        .list();
  }

  @Override
  public Optional<Household> findFor(UUID userId, UUID householdId) {
    return jdbc.sql(
            """
            select h.id, h.name, h.timezone, h.currency, h.version, m.role
            from household h join membership m on m.household_id = h.id
            where m.user_id = ? and h.id = ?
            """)
        .params(userId, householdId)
        .query((row, number) -> household(row))
        .optional();
  }

  @Override
  public boolean update(UUID householdId, long version, HouseholdDetails details) {
    var rows =
        jdbc.sql(
                """
                update household
                set name = :name, timezone = :timezone, currency = :currency,
                    version = version + 1
                where id = :id and version = :version
                """)
            .param("name", details.name())
            .param("timezone", details.timezone())
            .param("currency", details.currency())
            .param("id", householdId)
            .param("version", version)
            .update();
    return rows == 1;
  }

  private static Household household(ResultSet row) throws SQLException {
    return new Household(
        row.getObject("id", UUID.class),
        row.getString("name"),
        row.getString("timezone"),
        row.getString("currency"),
        row.getLong("version"),
        Role.valueOf(row.getString("role")));
  }
}
