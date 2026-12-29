package dev.homestock;

import dev.homestock.security.TestTokens;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Calls the running backend as a person would, and reads the answers as JSON. */
public record TestApi(int port) {
  public static final JsonMapper JSON = JsonMapper.builder().build();

  public record Answer(
      HttpStatus status, JsonNode body, @Nullable String location, String contentType) {}

  /** A token for a new person, because all tests share one database. */
  public static String newPerson(String name) {
    var subject = UUID.randomUUID().toString();
    return TestTokens.token(c -> c.subject(subject).claim("name", name));
  }

  /** A token for a new person whose account has this email address, and has verified it. */
  public static String newPerson(String name, String email) {
    return newPerson(name, email, true);
  }

  /**
   * @param verified null leaves the claim out
   */
  public static String newPerson(String name, String email, @Nullable Boolean verified) {
    var subject = UUID.randomUUID().toString();
    return TestTokens.token(c ->
        c.subject(subject)
            .claim("name", name)
            .claim("email", email)
            .claim("email_verified", verified));
  }

  public static ObjectNode newHousehold(String name) {
    return JSON.createObjectNode()
        .put("name", name)
        .put("timezone", "Europe/Berlin")
        .put("currency", "EUR");
  }

  public static JsonNode withoutInstance(JsonNode problem) {
    return ((ObjectNode) problem.deepCopy()).without("instance");
  }

  /** Gives someone a role in a household directly, as the database allows without invitations. */
  public static void join(JdbcClient jdbc, UUID householdId, UUID userId, String role) {
    jdbc.sql("insert into membership (household_id, user_id, role) values (?, ?, ?)")
        .params(householdId, userId, role)
        .update();
  }

  /** Runs both calls, released at the same moment, and returns their results. */
  public static <T> List<T> atOnce(Supplier<T> a, Supplier<T> b) throws Exception {
    var barrier = new CyclicBarrier(2);
    try (var threads = Executors.newFixedThreadPool(2)) {
      var first =
          threads.submit(() -> {
            barrier.await();
            return a.get();
          });
      var second =
          threads.submit(() -> {
            barrier.await();
            return b.get();
          });
      return List.of(first.get(), second.get());
    }
  }

  public Answer create(String token, String name) {
    return call(HttpMethod.POST, "/api/households", token, newHousehold(name).toString());
  }

  /** Our id of the person the token belongs to. */
  public UUID userId(String token) {
    return UUID.fromString(
        call(HttpMethod.GET, "/api/me", token, null).body().get("id").asString());
  }

  /** Adds something, as a tap with a new key. */
  public Answer add(String path, @Nullable String token, String body) {
    return add(path, token, body, UUID.randomUUID().toString());
  }

  public Answer add(String path, @Nullable String token, String body, @Nullable String key) {
    return call(HttpMethod.POST, path, token, body, key);
  }

  public Answer call(
      HttpMethod method, String path, @Nullable String token, @Nullable String body) {
    return call(method, path, token, body, null);
  }

  private Answer call(
      HttpMethod method,
      String path,
      @Nullable String token,
      @Nullable String body,
      @Nullable String key) {
    var request = RestClient.create("http://localhost:" + port).method(method).uri(path);
    if (token != null) {
      request.header("Authorization", "Bearer " + token);
    }
    if (key != null) {
      request.header("Idempotency-Key", key);
    }
    if (body != null) {
      request.contentType(MediaType.APPLICATION_JSON).body(body);
    }
    var response = request.retrieve().onStatus(s -> true, (req, res) -> {}).toEntity(String.class);
    var text = response.getBody();
    var type = response.getHeaders().getContentType();
    return new Answer(
        HttpStatus.valueOf(response.getStatusCode().value()),
        text == null ? JSON.missingNode() : JSON.readTree(text),
        response.getHeaders().getFirst("Location"),
        type == null ? "" : type.getType() + "/" + type.getSubtype());
  }
}
