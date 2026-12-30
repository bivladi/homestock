package dev.homestock.households.adapter.in.web;

import dev.homestock.contract.Member;
import dev.homestock.contract.MemberChange;
import dev.homestock.contract.MembersApi;
import dev.homestock.households.application.port.in.ManageMembers;
import dev.homestock.identity.application.port.in.CurrentUser;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Translates between the contract and the member use cases. No rules live here. */
@RestController
class MembersController implements MembersApi {
  private final ManageMembers members;
  private final CurrentUser currentUser;
  private final MembersWebMapper mapper;

  MembersController(ManageMembers members, CurrentUser currentUser, MembersWebMapper mapper) {
    this.members = members;
    this.currentUser = currentUser;
    this.mapper = mapper;
  }

  @Override
  public ResponseEntity<List<Member>> listMembers(UUID householdId) {
    return ResponseEntity.ok(mapper.members(members.list(currentUser.id(), householdId)));
  }

  @Override
  public ResponseEntity<Member> changeMemberRole(
      UUID householdId, UUID userId, MemberChange change) {
    var role = mapper.role(change.role());
    var member = members.changeRole(currentUser.id(), householdId, userId, role);
    return ResponseEntity.ok(mapper.member(member));
  }

  @Override
  public ResponseEntity<Void> removeMember(UUID householdId, UUID userId) {
    members.remove(currentUser.id(), householdId, userId);
    return ResponseEntity.noContent().build();
  }
}
