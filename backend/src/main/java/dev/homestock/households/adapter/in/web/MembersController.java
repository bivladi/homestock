package dev.homestock.households.adapter.in.web;

import dev.homestock.contract.Member;
import dev.homestock.contract.MemberChange;
import dev.homestock.contract.MembersApi;
import dev.homestock.households.application.port.in.ManageMembers;
import dev.homestock.households.domain.enums.Role;
import dev.homestock.identity.CurrentUserService;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Translates between the contract and the member use cases. No rules live here. */
@RestController
class MembersController implements MembersApi {
  private final ManageMembers members;
  private final CurrentUserService currentUser;

  MembersController(ManageMembers members, CurrentUserService currentUser) {
    this.members = members;
    this.currentUser = currentUser;
  }

  @Override
  public ResponseEntity<List<Member>> listMembers(UUID householdId) {
    var list =
        members.list(currentUser.currentUserId(), householdId).stream()
            .map(MembersController::member)
            .toList();
    return ResponseEntity.ok(list);
  }

  @Override
  public ResponseEntity<Member> changeMemberRole(
      UUID householdId, UUID userId, MemberChange change) {
    var role = Role.valueOf(change.role().name());
    var member = members.changeRole(currentUser.currentUserId(), householdId, userId, role);
    return ResponseEntity.ok(member(member));
  }

  @Override
  public ResponseEntity<Void> removeMember(UUID householdId, UUID userId) {
    members.remove(currentUser.currentUserId(), householdId, userId);
    return ResponseEntity.noContent().build();
  }

  private static Member member(dev.homestock.households.domain.model.Member m) {
    return new Member(
        m.userId(),
        m.name(),
        HouseholdsController.role(m.role()),
        m.joinedAt().atOffset(ZoneOffset.UTC));
  }
}
