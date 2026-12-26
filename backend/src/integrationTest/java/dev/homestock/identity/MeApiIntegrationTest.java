package dev.homestock.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import dev.homestock.DatabaseTest;
import dev.homestock.security.TestTokens;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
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
  void twoFirstCallsAtOnceCreateOneUser() throws Exception {
    try (var threads = Executors.newFixedThreadPool(2)) {
      for (var round = 0; round < 20; round++) {
        var token = TestTokens.token(c -> c.subject(UUID.randomUUID().toString()));
        var start = new CyclicBarrier(2);
        Callable<Object> firstCall =
            () -> {
              start.await();
              return me(token).getBody().get("id");
            };
        var ids = threads.invokeAll(List.of(firstCall, firstCall));

        assertThat(ids.get(0).get()).isNotNull().isEqualTo(ids.get(1).get());
      }
    }
  }

  @Test
  void neverUsesTheEmailOrSubjectAsTheName() {
    var withEmail = me(TestTokens.token(c -> c.subject(subject).claim("email", "ben@example.com")));
    var withNothing = me(TestTokens.token(c -> c.subject(subject).claim("name", " ")));

    assertThat(withEmail.getBody())
        .containsEntry("name", "Unnamed user")
        .containsEntry("email", "ben@example.com");
    assertThat(withNothing.getBody()).containsEntry("name", "Unnamed user");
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
