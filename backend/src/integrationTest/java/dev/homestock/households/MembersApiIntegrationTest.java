package dev.homestock.households;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import dev.homestock.DatabaseTest;
import dev.homestock.TestApi;
import dev.homestock.TestApi.Answer;
import dev.homestock.security.TestTokens;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;

/** /api/households/{id}/members: spec 2.3, the rows for viewing, leaving and managing members. */
@SpringBootTest(webEnvironment = RANDOM_PORT)
class MembersApiIntegrationTest extends DatabaseTest {
  enum Role {
    VIEWER,
    MEMBER,
    ADMIN,
    OWNER
  }

  record Person(String token, UUID id) {}

  @LocalServerPort int port;
  @Autowired JdbcClient jdbc;

  /** Written out here, not taken from Permissions, so a wrong rule there cannot pass. */
  static boolean mayManage(Role actor, Role target) {
    return actor == Role.OWNER
        || (actor == Role.ADMIN && (target == Role.MEMBER || target == Role.VIEWER));
  }

  static boolean mayAssign(Role actor, Role role) {
    return mayManage(actor, role);
  }

  // Permissions first: who is refused.

  @Test
  void nonMemberGets404LikeAnUnknownHousehold() {
    var owner = person("Olivia");
    var id = household(owner);
    var stranger = person("Sam");

    var nonMember = list(stranger, id);
    var unknown = list(stranger, UUID.randomUUID());

    assertThat(nonMember.status()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(TestApi.withoutInstance(nonMember.body()))
        .isEqualTo(TestApi.withoutInstance(unknown.body()));
    assertThat(remove(stranger, id, owner.id()).status()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(changeRole(stranger, id, owner.id(), "VIEWER").status())
        .isEqualTo(HttpStatus.NOT_FOUND);
  }

  @Test
  void callsWithoutTokenGet401() {
    var owner = person("Olivia");
    var id = household(owner);

    assertThat(api().call(HttpMethod.GET, members(id), null, null).status())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(api().call(HttpMethod.DELETE, member(id, owner.id()), null, null).status())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  static List<Object[]> roleChanges() {
    var cases = new java.util.ArrayList<Object[]>();
    for (var actor : Role.values()) {
      for (var target : Role.values()) {
        for (var role : Role.values()) {
          cases.add(new Object[] {actor, target, role});
        }
      }
    }
    return cases;
  }

  @ParameterizedTest(name = "{0} gives a {1} the role {2}")
  @MethodSource("roleChanges")
  void changesRolesAsTheSpecSays(Role actorRole, Role targetRole, Role newRole) {
    var owner = person("Olivia");
    var id = household(owner);
    var actor = actorRole == Role.OWNER ? owner : memberWith(actorRole, id);
    var target = memberWith(targetRole, id);

    var answer = changeRole(actor, id, target.id(), newRole.name());

    if (mayManage(actorRole, targetRole) && mayAssign(actorRole, newRole)) {
      assertThat(answer.status()).isEqualTo(HttpStatus.OK);
      assertThat(answer.body().get("role").asString()).isEqualTo(newRole.name());
      assertThat(roleOf(owner, id, target.id())).isEqualTo(newRole.name());
    } else {
      assertThat(answer.status()).isEqualTo(HttpStatus.FORBIDDEN);
      assertThat(answer.body().get("code").asString()).isEqualTo("not-allowed");
      assertThat(roleOf(owner, id, target.id())).isEqualTo(targetRole.name());
    }
  }

  static List<Object[]> removals() {
    var cases = new java.util.ArrayList<Object[]>();
    for (var actor : Role.values()) {
      for (var target : Role.values()) {
        cases.add(new Object[] {actor, target});
      }
    }
    return cases;
  }

  @ParameterizedTest(name = "{0} removes a {1}")
  @MethodSource("removals")
  void removesAsTheSpecSays(Role actorRole, Role targetRole) {
    var owner = person("Olivia");
    var id = household(owner);
    var actor = actorRole == Role.OWNER ? owner : memberWith(actorRole, id);
    var target = memberWith(targetRole, id);

    var answer = remove(actor, id, target.id());

    if (mayManage(actorRole, targetRole)) {
      assertThat(answer.status()).isEqualTo(HttpStatus.NO_CONTENT);
      assertThat(roleOf(owner, id, target.id())).isNull();
    } else {
      assertThat(answer.status()).isEqualTo(HttpStatus.FORBIDDEN);
      assertThat(answer.body().get("code").asString()).isEqualTo("not-allowed");
      assertThat(roleOf(owner, id, target.id())).isEqualTo(targetRole.name());
    }
  }

  @Test
  void adminCannotPromoteThemselves() {
    var owner = person("Olivia");
    var id = household(owner);
    var admin = memberWith(Role.ADMIN, id);

    var answer = changeRole(admin, id, admin.id(), "OWNER");

    assertThat(answer.status()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(roleOf(owner, id, admin.id())).isEqualTo("ADMIN");
  }

  // Then what works.

  @ParameterizedTest
  @EnumSource(Role.class)
  void everyRoleSeesMembersOwnersFirstThenByName(Role role) {
    var owner = person("Olivia");
    var id = household(owner);
    memberWith(Role.VIEWER, id, "anna");
    memberWith(Role.VIEWER, id, "Bea");
    var caller = role == Role.OWNER ? owner : memberWith(role, id, "Zoe");

    var answer = list(caller, id);

    assertThat(answer.status()).isEqualTo(HttpStatus.OK);
    var names = answer.body().valueStream().map(m -> m.get("name").asString()).toList();
    assertThat(names.getFirst()).isEqualTo("Olivia");
    assertThat(names).containsSubsequence("anna", "Bea");
    var first = answer.body().get(0);
    assertThat(first.get("userId").asString()).isEqualTo(owner.id().toString());
    assertThat(first.get("role").asString()).isEqualTo("OWNER");
    assertThat(first.has("joinedAt")).isTrue();
    assertThat(first.has("email")).isFalse();
  }

  @Test
  void aMemberWithoutANameDoesNotShowTheirEmail() {
    var owner = person("Olivia");
    var id = household(owner);
    var subject = UUID.randomUUID().toString();
    var token = TestTokens.token(c -> c.subject(subject).claim("email", "ben@example.com"));
    TestApi.join(jdbc, id, api().userId(token), "MEMBER");

    var members = list(owner, id).body();

    assertThat(members.get(1).get("name").asString()).isEqualTo("Unnamed user");
    assertThat(members.toString()).doesNotContain("ben@example.com");
  }

  @ParameterizedTest
  @EnumSource(
      value = Role.class,
      names = {"VIEWER", "MEMBER", "ADMIN"})
  void anyoneCanLeave(Role role) {
    var owner = person("Olivia");
    var id = household(owner);
    var leaver = memberWith(role, id);

    assertThat(remove(leaver, id, leaver.id()).status()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(list(leaver, id).status()).isEqualTo(HttpStatus.NOT_FOUND);
  }

  @Test
  void oneOfTwoOwnersCanLeave() {
    var owner = person("Olivia");
    var id = household(owner);
    var second = memberWith(Role.OWNER, id);

    assertThat(remove(owner, id, owner.id()).status()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(roleOf(second, id, second.id())).isEqualTo("OWNER");
  }

  @Test
  void lastOwnerCannotLeave() {
    var owner = person("Olivia");
    var id = household(owner);

    var answer = remove(owner, id, owner.id());

    assertLastOwner(answer);
    assertThat(roleOf(owner, id, owner.id())).isEqualTo("OWNER");
  }

  @Test
  void lastOwnerCannotDemoteThemselves() {
    var owner = person("Olivia");
    var id = household(owner);

    assertLastOwner(changeRole(owner, id, owner.id(), "ADMIN"));
    assertThat(roleOf(owner, id, owner.id())).isEqualTo("OWNER");
  }

  @Test
  void secondOwnerMayDemoteTheFirst() {
    var owner = person("Olivia");
    var id = household(owner);
    var second = memberWith(Role.OWNER, id);

    assertThat(changeRole(second, id, owner.id(), "VIEWER").status()).isEqualTo(HttpStatus.OK);
    assertThat(roleOf(second, id, owner.id())).isEqualTo("VIEWER");
  }

  @Test
  void unknownTargetGets404() {
    var owner = person("Olivia");
    var id = household(owner);
    var stranger = person("Sam");

    var answer = remove(owner, id, stranger.id());

    assertThat(answer.status()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(answer.body().get("code").asString()).isEqualTo("member-not-found");
    assertThat(changeRole(owner, id, UUID.randomUUID(), "VIEWER").body().get("code").asString())
        .isEqualTo("member-not-found");
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"role\":\"owner\"}", "{\"role\":\"GUEST\"}", "{}", "[]"})
  void unknownRoleGives400(String body) {
    var owner = person("Olivia");
    var id = household(owner);
    var member = memberWith(Role.MEMBER, id);

    var answer = api().call(HttpMethod.PATCH, member(id, member.id()), owner.token(), body);

    assertThat(answer.status()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(answer.body().get("code").asString()).isEqualTo("invalid-request");
    assertThat(roleOf(owner, id, member.id())).isEqualTo("MEMBER");
  }

  private static void assertLastOwner(Answer answer) {
    assertThat(answer.status()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(answer.body().get("code").asString()).isEqualTo("last-owner");
  }

  private TestApi api() {
    return new TestApi(port);
  }

  private Person person(String name) {
    var token = TestApi.newPerson(name);
    return new Person(token, api().userId(token));
  }

  private UUID household(Person owner) {
    return UUID.fromString(api().create(owner.token(), "Home").body().get("id").asString());
  }

  private Person memberWith(Role role, UUID householdId) {
    return memberWith(role, householdId, role + " Person");
  }

  private Person memberWith(Role role, UUID householdId, String name) {
    var person = person(name);
    TestApi.join(jdbc, householdId, person.id(), role.name());
    return person;
  }

  private @Nullable String roleOf(Person caller, UUID householdId, UUID userId) {
    return jdbc.sql("select role from membership where household_id = ? and user_id = ?")
        .params(householdId, userId)
        .query(String.class)
        .optional()
        .orElse(null);
  }

  private static String members(UUID householdId) {
    return "/api/households/" + householdId + "/members";
  }

  private static String member(UUID householdId, UUID userId) {
    return members(householdId) + "/" + userId;
  }

  private Answer list(Person caller, UUID householdId) {
    return api().call(HttpMethod.GET, members(householdId), caller.token(), null);
  }

  private Answer changeRole(Person caller, UUID householdId, UUID userId, String role) {
    return api()
        .call(
            HttpMethod.PATCH,
            member(householdId, userId),
            caller.token(),
            "{\"role\":\"" + role + "\"}");
  }

  private Answer remove(Person caller, UUID householdId, UUID userId) {
    return api().call(HttpMethod.DELETE, member(householdId, userId), caller.token(), null);
  }
}
