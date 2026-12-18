package dev.homestock.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import dev.homestock.DatabaseTest;
import dev.homestock.security.TestTokens;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = RANDOM_PORT)
class MeApiIntegrationTest extends DatabaseTest {
  @LocalServerPort int port;

  final String subject = UUID.randomUUID().toString();

  @Test
  void firstCallCreatesTheUser() {
    var me =
        me(
            TestTokens.token(c ->
                c.subject(subject).claim("name", "Anna Adams").claim("email", "anna@example.com")));

    assertThat(me.getStatusCode()).isEqualTo(HttpStatus.OK);
    var body = me.getBody();
    assertThat(body).isNotNull();
    assertThat(UUID.fromString((String) body.get("id")).version()).isEqualTo(7);
    assertThat(body)
        .containsEntry("name", "Anna Adams")
        .containsEntry("email", "anna@example.com")
        .containsEntry("client", "homestock-bff");
  }

  @Test
  void laterCallKeepsTheIdAndRefreshesTheName() {
    var first = me(TestTokens.token(c -> c.subject(subject).claim("name", "Anna Adams")));
    var second =
        me(
            TestTokens.token(c ->
                c.subject(subject).claim("name", "Anna Brown").claim("azp", "homestock-agent")));

    assertThat(second.getBody()).containsEntry("id", first.getBody().get("id"));
    assertThat(second.getBody())
        .containsEntry("name", "Anna Brown")
        .containsEntry("client", "homestock-agent");
  }

  @Test
  void usesTheEmailWhenTheTokenHasNoName() {
    var me = me(TestTokens.token(c -> c.subject(subject).claim("email", "ben@example.com")));

    assertThat(me.getBody()).containsEntry("name", "ben@example.com");
  }

  @Test
  void refusesACallWithoutToken() {
    var response =
        client()
            .get()
            .uri("/api/me")
            .retrieve()
            .onStatus(s -> true, (req, res) -> {})
            .toEntity(String.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(response.getBody()).isNull();
  }

  @Test
  void callsWithATokenNeedNoCsrfToken() {
    // Java has no cookies, so a POST with a token reaches the app: 405, as /api/me has no POST.
    var response =
        client()
            .post()
            .uri("/api/me")
            .header("Authorization", "Bearer " + TestTokens.token(c -> c.subject(subject)))
            .retrieve()
            .onStatus(s -> true, (req, res) -> {})
            .toEntity(String.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
  }

  ResponseEntity<Map<String, Object>> me(String token) {
    return client()
        .get()
        .uri("/api/me")
        .header("Authorization", "Bearer " + token)
        .retrieve()
        .onStatus(s -> true, (req, res) -> {})
        .toEntity(new ParameterizedTypeReference<>() {});
  }

  RestClient client() {
    return RestClient.create("http://localhost:" + port);
  }
}
