package dev.homestock.households;

import static dev.homestock.households.TestApi.newHousehold;
import static dev.homestock.households.TestApi.newPerson;
import static dev.homestock.households.TestApi.withoutInstance;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import dev.homestock.DatabaseTest;
import dev.homestock.households.TestApi.Answer;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

@SpringBootTest(webEnvironment = RANDOM_PORT)
class HouseholdsApiIntegrationTest extends DatabaseTest {
  @LocalServerPort int port;

  // A new pair of people for every test, because all tests share one database.
  final String anna = newPerson("Anna Adams");
  final String ben = newPerson("Ben Brown");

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
  void storesANameOf80Emoji() {
    var name = "👨‍👩‍👧".repeat(80);

    var created = create(anna, name);

    assertThat(created.status()).isEqualTo(HttpStatus.CREATED);
    var id = created.body().get("id").asString();
    assertThat(
            call(HttpMethod.GET, "/api/households/" + id, anna, null).body().get("name").asString())
        .isEqualTo(name);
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

  Answer create(String token, String name) {
    return api().create(token, name);
  }

  Answer call(HttpMethod method, String path, @Nullable String token, @Nullable String body) {
    return api().call(method, path, token, body);
  }

  TestApi api() {
    return new TestApi(port);
  }
}
