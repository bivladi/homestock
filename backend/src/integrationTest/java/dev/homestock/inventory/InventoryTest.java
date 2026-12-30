package dev.homestock.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import dev.homestock.DatabaseTest;
import dev.homestock.TestApi;
import dev.homestock.TestApi.Answer;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;

/** A new household for each test, with one person in every role, and a stranger. */
@SpringBootTest(webEnvironment = RANDOM_PORT)
abstract class InventoryTest extends DatabaseTest {
  @LocalServerPort int port;
  @Autowired JdbcClient jdbc;

  TestApi api;
  UUID household;
  String owner;
  String admin;
  String member;
  String viewer;
  String stranger;

  @BeforeEach
  void createHousehold() {
    api = new TestApi(port);
    owner = TestApi.newPerson("Olga Owner");
    household = newHousehold(owner);
    admin = join("ADMIN");
    member = join("MEMBER");
    viewer = join("VIEWER");
    stranger = TestApi.newPerson("Sam Stranger");
  }

  UUID newHousehold(String token) {
    return UUID.fromString(api.create(token, "Home").body().get("id").asString());
  }

  private String join(String role) {
    var token = TestApi.newPerson("The " + role);
    TestApi.join(jdbc, household, api.userId(token), role);
    return token;
  }

  String path(String rest) {
    return path(household, rest);
  }

  static String path(UUID household, String rest) {
    return "/api/households/" + household + rest;
  }

  Answer get(String token, String rest) {
    return api.call(HttpMethod.GET, path(rest), token, null);
  }

  Answer patch(@Nullable String token, String rest, String body) {
    return api.call(HttpMethod.PATCH, path(rest), token, body);
  }

  Answer delete(@Nullable String token, String rest) {
    return api.call(HttpMethod.DELETE, path(rest), token, null);
  }

  /** Adds a place as the MEMBER. */
  UUID newPlace(String name) {
    var body = TestApi.JSON.createObjectNode().put("name", name).toString();
    return idOf(api.add(path("/places"), member, body));
  }

  /** Adds an item as the MEMBER, from its JSON with single quotes. */
  UUID newItem(String body) {
    return idOf(api.add(path("/items"), member, json(body)));
  }

  /** Uses one of an item. */
  Answer use(@Nullable String token, UUID item) {
    return api.add(path("/changes"), token, using(item));
  }

  Answer undo(String token, UUID change) {
    return api.add(path("/changes"), token, undoing(change));
  }

  static String using(UUID item) {
    return json("{'type': 'USED', 'itemId': '%s', 'quantity': 1}".formatted(item));
  }

  static String undoing(UUID change) {
    return json("{'type': 'UNDO', 'changeId': '%s'}".formatted(change));
  }

  /** What the database keeps about the changes of an item, oldest first. Without nulls. */
  List<Map<String, Object>> changesOf(UUID item) {
    return jdbc
        .sql(
            """
            select kind, user_id, amount_difference, amount_after, counting, running_low
            from item_change where item_id = ? order by id
            """)
        .param(item)
        .query()
        .listOfRows()
        .stream()
        .map(row ->
            row.entrySet().stream()
                .filter(column -> column.getValue() != null)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)))
        .toList();
  }

  static UUID idOf(Answer answer) {
    assertThat(answer.status().is2xxSuccessful()).as(answer.body().toString()).isTrue();
    return UUID.fromString(answer.body().get("id").asString());
  }

  static String json(String text) {
    return text.replace('\'', '"');
  }

  static List<String> texts(Answer list, String field) {
    return list.body().valueStream().map(one -> one.get(field).asString()).toList();
  }

  static void assertProblem(Answer answer, HttpStatus status, String code) {
    assertThat(answer.status()).as(answer.body().toString()).isEqualTo(status);
    assertThat(answer.contentType()).isEqualTo("application/problem+json");
    assertThat(answer.body().get("code").asString()).isEqualTo(code);
  }

  static void assertInvalid(Answer answer, String code, String field) {
    assertProblem(answer, HttpStatus.BAD_REQUEST, code);
    assertThat(answer.body().get("field").asString()).isEqualTo(field);
  }

  void assertSum(UUID item) {
    var agrees =
        jdbc.sql(
                """
                select coalesce(amount, 0) = (select coalesce(sum(amount_difference), 0)
                  from item_change where item_id = item.id)
                from item where id = ?
                """)
            .param(item)
            .query(Boolean.class)
            .single();
    assertThat(agrees).as("the amount is the sum of %s", changesOf(item)).isTrue();
  }

  JsonNode newest() {
    return get(member, "/changes").body().get("changes").get(0);
  }

  static UUID idOf(JsonNode change) {
    return UUID.fromString(change.get("id").asString());
  }

  int amountOf(UUID item) {
    return get(member, "/items/" + item).body().get("amount").asInt();
  }

  Answer addText(String text) {
    var body = TestApi.JSON.createObjectNode().put("text", text).toString();
    return api.add(path("/shopping-list/entries"), member, body);
  }

  /** The open entry with this name. */
  JsonNode entry(String name) {
    return get(member, "/shopping-list/entries")
        .body()
        .valueStream()
        .filter(one -> one.get("name").asString().equals(name))
        .findFirst()
        .orElseThrow();
  }

  static String address(JsonNode entry) {
    return "/shopping-list/entries/" + entry.get("id").asString();
  }

  Answer order(JsonNode entry, @Nullable Integer quantity) {
    return set(entry, "ORDERED", quantity);
  }

  /** Bought, or arrived. */
  Answer done(JsonNode entry, @Nullable Integer quantity) {
    return set(entry, "DONE", quantity);
  }

  Answer set(JsonNode entry, String status, @Nullable Integer quantity) {
    var body =
        TestApi.JSON
            .createObjectNode()
            .put("version", entry.get("version").asLong())
            .put("status", status);
    if (quantity != null) {
      body.put("quantity", quantity);
    }
    return patch(member, address(entry), body.toString());
  }
}
