package dev.homestock.identity.infrastructure;

import dev.homestock.identity.domain.AppUser;
import dev.homestock.identity.domain.AppUserRepository;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAppUserRepository implements AppUserRepository {
  private final JdbcClient jdbc;

  JdbcAppUserRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public AppUser save(String issuer, String subject, String displayName, @Nullable String email) {
    // One statement, so two first calls at the same moment cannot create two users.
    return jdbc.sql(
            """
            insert into app_user (issuer, subject, display_name, email)
            values (:issuer, :subject, :displayName, :email)
            on conflict (issuer, subject) do update
              set display_name = excluded.display_name,
                  email = excluded.email,
                  updated_at = now()
            returning id, issuer, subject, display_name, email
            """)
        .param("issuer", issuer)
        .param("subject", subject)
        .param("displayName", displayName)
        .param("email", email)
        .query((row, number) ->
            new AppUser(
                row.getObject("id", java.util.UUID.class),
                row.getString("issuer"),
                row.getString("subject"),
                row.getString("display_name"),
                row.getString("email")))
        .single();
  }
}
