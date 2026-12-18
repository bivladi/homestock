package dev.homestock.bff;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.HttpCookie;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.ResponseEntity;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.web.client.RestClient;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/** Sessions are kept in Postgres, signed in as the BFF's own database user. */
class SessionStoreIntegrationTest {
  static final Path COMPOSE = Path.of("../deploy/compose");
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer(
              DockerImageName.parse(composeImage("postgres")).asCompatibleSubstituteFor("postgres"))
          .withDatabaseName("homestock")
          .withCopyFileToContainer(
              MountableFile.forHostPath(COMPOSE.resolve("postgres/init.sh"), 0755),
              "/docker-entrypoint-initdb.d/init.sh");

  static {
    POSTGRES.start();
  }

  @AfterAll
  static void stop() {
    POSTGRES.stop();
  }

  @Test
  void anotherBffReadsTheSessionAfterARestart() {
    String sessionId;
    try (var bff = start()) {
      sessionId = sessionId(signInStart(bff, "/households/7"));
    }
    try (var bff = start()) {
      @SuppressWarnings("unchecked") // Spring Session's repository is generic in its session type.
      SessionRepository<Session> sessions = bff.getBean(SessionRepository.class);
      var session = sessions.findById(sessionId);
      assertThat(session).isNotNull();
      assertThat((String) session.getAttribute(ReturnToPage.SESSION_ATTRIBUTE))
          .isEqualTo("/households/7");
    }
  }

  @Test
  void sessionCookieIsHttpOnlyLaxAndSecure() {
    try (var bff = start()) {
      var header = signInStart(bff).getHeaders().get("Set-Cookie");
      assertThat(header).isNotNull();
      var session = header.stream().filter(h -> h.startsWith("SESSION=")).findFirst().orElseThrow();
      assertThat(session).contains("HttpOnly").contains("SameSite=Lax").contains("Secure");
    }
  }

  @Test
  void sessionCookieIsNotSecureForLocalDevelopment() {
    try (var bff = start("local")) {
      var header = signInStart(bff).getHeaders().get("Set-Cookie");
      assertThat(header).isNotNull();
      var session = header.stream().filter(h -> h.startsWith("SESSION=")).findFirst().orElseThrow();
      assertThat(session).contains("HttpOnly").contains("SameSite=Lax").doesNotContain("Secure");
    }
  }

  static ConfigurableApplicationContext start(String... profiles) {
    // Arguments, because they win over application.yaml, unlike default properties.
    return new SpringApplicationBuilder(BffApplication.class)
        .profiles(profiles)
        .run(
            "--server.port=0",
            "--homestock.db-url=" + POSTGRES.getJdbcUrl(),
            "--homestock.bff-client-secret=test-secret");
  }

  static ResponseEntity<Void> signInStart(ConfigurableApplicationContext bff) {
    return signInStart(bff, "/");
  }

  static ResponseEntity<Void> signInStart(ConfigurableApplicationContext bff, String returnTo) {
    return RestClient.builder()
        .baseUrl("http://localhost:" + port(bff))
        .build()
        .get()
        .uri("/oauth2/authorization/homestock?returnTo={page}", returnTo)
        .retrieve()
        .onStatus(status -> true, (request, response) -> {})
        .toBodilessEntity();
  }

  /** The session cookie holds the session id in Base64. */
  static String sessionId(ResponseEntity<Void> response) {
    List<String> headers = response.getHeaders().getOrEmpty("Set-Cookie");
    var cookie =
        headers.stream()
            .flatMap(header -> HttpCookie.parse(header).stream())
            .filter(c -> c.getName().equals("SESSION"))
            .map(HttpCookie::getValue)
            .findFirst()
            .orElseThrow();
    return new String(Base64.getDecoder().decode(cookie), StandardCharsets.UTF_8);
  }

  static int port(ConfigurableApplicationContext context) {
    return Integer.parseInt(context.getEnvironment().getRequiredProperty("local.server.port"));
  }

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
