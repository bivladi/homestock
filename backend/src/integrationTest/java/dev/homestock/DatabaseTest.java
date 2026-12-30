package dev.homestock;

import dev.homestock.security.TestTokens;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * Starts Postgres once for all integration tests, set up by the same image and script as the local
 * stack, and signs in as the Java app's own database user.
 */
public abstract class DatabaseTest {
  static final Path COMPOSE = Path.of("../deploy/compose");
  protected static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(
              DockerImageName.parse(composeImage("postgres")).asCompatibleSubstituteFor("postgres"))
          .withDatabaseName("homestock")
          .withCopyFileToContainer(
              MountableFile.forHostPath(COMPOSE.resolve("postgres/init.sh"), 0755),
              "/docker-entrypoint-initdb.d/init.sh");
  static final String KEYCLOAK_URL = TestTokens.startKeyServer();

  static {
    POSTGRES.start();
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("homestock.db-url", POSTGRES::getJdbcUrl);
    registry.add("homestock.issuer", () -> TestTokens.ISSUER);
    registry.add("homestock.keycloak-url", () -> KEYCLOAK_URL);
  }

  /** The image of a service in compose.yaml, so tests use the version the stack uses. */
  static String composeImage(String service) {
    try {
      var compose = Files.readString(COMPOSE.resolve("compose.yaml"));
      var matcher = Pattern.compile("\\n  " + service + ":\\n    image: (\\S+)").matcher(compose);
      if (!matcher.find()) {
        throw new IllegalStateException("compose.yaml has no image for " + service);
      }
      return matcher.group(1);
    } catch (java.io.IOException e) {
      throw new IllegalStateException(e);
    }
  }
}
