package dev.homestock.households.adapter.out.persistence.repository;

import dev.homestock.households.adapter.out.persistence.entity.MembershipEntity;
import dev.homestock.households.adapter.out.persistence.entity.MembershipId;
import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.model.Member;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MembershipJpaRepository extends JpaRepository<MembershipEntity, MembershipId> {
  @Query(
      """
      select new dev.homestock.households.domain.model.Member(
        m.id.userId, u.displayName, m.role, m.joinedAt)
      from MembershipEntity m join MemberUserEntity u on u.id = m.id.userId
      where m.id.householdId = :householdId
      order by
        case m.role when OWNER then 0 when ADMIN then 1 when MEMBER then 2 else 3 end,
        lower(u.displayName), m.id.userId
      """)
  List<Member> members(UUID householdId);

  /** The email is compared in lower case, so the argument has to be in lower case. */
  @Query(
      """
      select count(m) > 0
      from MembershipEntity m join MemberUserEntity u on u.id = m.id.userId
      where m.id.householdId = :householdId and lower(u.email) = :email
      """)
  boolean hasMemberWithEmail(UUID householdId, String email);

  long countByIdHouseholdIdAndRole(UUID householdId, Role role);

  @Modifying
  @Query("delete from MembershipEntity m where m.id.householdId = :householdId")
  void deleteAllOf(UUID householdId);
}
