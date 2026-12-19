package dev.homestock.households;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import dev.homestock.DatabaseTest;
import dev.homestock.security.TestTokens;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@SpringBootTest(webEnvironment = RANDOM_PORT)
class HouseholdsApiIntegrationTest extends DatabaseTest {
  static final JsonMapper JSON = JsonMapper.builder().build();

  @LocalServerPort int port;

  // A new pair of people for every test, because all tests share one database.
  final String anna = token("Anna Adams");
  final String ben = token("Ben Brown");

  @Test
  void creatorBecomesOwner() {
    var created = create(anna, "Home");

    assertThat(created.status()).isEqualTo(HttpStatus.CREATED);
    var id = created.body().get("id").asString();
    assertThat(UUID.fromString(id).version()).isEqualTo(7);
    assertThat(created.location()).isEqualTo("/api/households/" + id);
    assertThat(created.body().get("name").asString()).isEqualTo("Home");
    assertThat(created.body().get("timezone").asString()).isEqualTo("Europe/Berlin");
    assertThat(created.body().get("currency").asString()).isEqualTo("EUR");
    assertThat(created.body().get("role").asString()).isEqualTo("OWNER");
    assertThat(created.body().get("version").asLong()).isZero();

    var read = call(HttpMethod.GET, "/api/households/" + id, anna, null);
    assertThat(read.status()).isEqualTo(HttpStatus.OK);
    assertThat(read.body()).isEqualTo(created.body());
  }

  @Test
  void listShowsOwnHouseholdsWithRole() {
    create(anna, "Zuhause");
    create(anna, "Apartment");

    var list = call(HttpMethod.GET, "/api/households", anna, null);

    assertThat(list.status()).isEqualTo(HttpStatus.OK);
    assertThat(list.body().findValuesAsString("name")).containsExactly("Apartment", "Zuhause");
    assertThat(list.body().findValuesAsString("role")).containsExactly("OWNER", "OWNER");
    assertThat(call(HttpMethod.GET, "/api/households", ben, null).body()).isEmpty();
  }

  @Test
  void nonMemberAndUnknownIdGetTheSame404() {
    var id = create(anna, "Home").body().get("id").asString();

    var nonMember = call(HttpMethod.GET, "/api/households/" + id, ben, null);
    var unknown = call(HttpMethod.GET, "/api/households/" + UUID.randomUUID(), ben, null);

    assertThat(nonMember.status()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(unknown.status()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(nonMember.contentType()).isEqualTo("application/problem+json");
    assertThat(nonMember.body().get("code").asString()).isEqualTo("household-not-found");
    assertThat(withoutInstance(nonMember.body())).isEqualTo(withoutInstance(unknown.body()));
  }

  @Test
  void invalidDetailsGive400WithTheField() {
    for (var field : Map.of("name", "   ", "timezone", "Mars/Base", "currency", "eur").entrySet()) {
      var body = newHousehold("Home");
      body.put(field.getKey(), field.getValue());

      var response = call(HttpMethod.POST, "/api/households", anna, body.toString());

      assertThat(response.status()).as(field.getKey()).isEqualTo(HttpStatus.BAD_REQUEST);
      assertThat(response.body().get("code").asString()).isEqualTo("invalid-household");
      assertThat(response.body().get("field").asString()).isEqualTo(field.getKey());
    }
    assertThat(call(HttpMethod.GET, "/api/households", anna, null).body()).isEmpty();
  }

  @Test
  void malformedBodyGives400() {
    for (var body : new String[] {"{", "{\"name\": \"Home\"}", "[]"}) {
      var response = call(HttpMethod.POST, "/api/households", anna, body);

      assertThat(response.status()).as(body).isEqualTo(HttpStatus.BAD_REQUEST);
      assertThat(response.body().get("code").asString()).isEqualTo("invalid-request");
    }
  }

  @Test
  void malformedIdGives404() {
    var response = call(HttpMethod.GET, "/api/households/not-an-id", anna, null);

    assertThat(response.status()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(response.body().get("code").asString()).isEqualTo("household-not-found");
  }

  @Test
  void callWithoutTokenGets401() {
    assertThat(call(HttpMethod.GET, "/api/households", null, null).status())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  record Answer(HttpStatus status, JsonNode body, @Nullable String location, String contentType) {}

  static String token(String name) {
    var subject = UUID.randomUUID().toString();
    return TestTokens.token(c -> c.subject(subject).claim("name", name));
  }

  static ObjectNode newHousehold(String name) {
    return JSON.createObjectNode()
        .put("name", name)
        .put("timezone", "Europe/Berlin")
        .put("currency", "EUR");
  }

  Answer create(String token, String name) {
    return call(HttpMethod.POST, "/api/households", token, newHousehold(name).toString());
  }

  static JsonNode withoutInstance(JsonNode problem) {
    return ((ObjectNode) problem.deepCopy()).without("instance");
  }

  Answer call(HttpMethod method, String path, @Nullable String token, @Nullable String body) {
    var request = RestClient.create("http://localhost:" + port).method(method).uri(path);
    if (token != null) {
      request.header("Authorization", "Bearer " + token);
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
