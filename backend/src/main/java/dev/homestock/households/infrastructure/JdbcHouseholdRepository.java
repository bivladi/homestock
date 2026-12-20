package dev.homestock.households.infrastructure;

import dev.homestock.households.domain.Household;
import dev.homestock.households.domain.HouseholdDetails;
import dev.homestock.households.domain.HouseholdRepository;
import dev.homestock.households.domain.HouseholdSummary;
import dev.homestock.households.domain.Member;
import dev.homestock.households.domain.Role;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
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

  @Override
  public boolean lock(UUID householdId) {
    return jdbc.sql("select id from household where id = ? for update")
        .param(householdId)
        .query(UUID.class)
        .optional()
        .isPresent();
  }

  // app_user belongs to the identity module. Both tables are in the core schema, and this is the
  // only query outside identity that reads it, for the display names.
  @Override
  public List<Member> members(UUID householdId) {
    return jdbc.sql(
            """
            select m.user_id, u.display_name, m.role, m.joined_at
            from membership m join app_user u on u.id = m.user_id
            where m.household_id = ?
            order by case m.role
                       when 'OWNER' then 0 when 'ADMIN' then 1 when 'MEMBER' then 2 else 3
                     end,
                     lower(u.display_name), m.user_id
            """)
        .param(householdId)
        .query((row, number) ->
            new Member(
                row.getObject("user_id", UUID.class),
                row.getString("display_name"),
                Role.valueOf(row.getString("role")),
                row.getObject("joined_at", OffsetDateTime.class).toInstant()))
        .list();
  }

  @Override
  public Optional<Role> roleOf(UUID householdId, UUID userId) {
    return jdbc.sql("select role from membership where household_id = ? and user_id = ?")
        .params(householdId, userId)
        .query((row, number) -> Role.valueOf(row.getString("role")))
        .optional();
  }

  @Override
  public long owners(UUID householdId) {
    return jdbc.sql("select count(*) from membership where household_id = ? and role = 'OWNER'")
        .param(householdId)
        .query(Long.class)
        .single();
  }

  @Override
  public void changeRole(UUID householdId, UUID userId, Role role) {
    jdbc.sql("update membership set role = ? where household_id = ? and user_id = ?")
        .params(role.name(), householdId, userId)
        .update();
  }

  @Override
  public void remove(UUID householdId, UUID userId) {
    jdbc.sql("delete from membership where household_id = ? and user_id = ?")
        .params(householdId, userId)
        .update();
  }
}
