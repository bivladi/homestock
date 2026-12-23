package dev.homestock.households.infrastructure;

import dev.homestock.households.domain.Member;
import dev.homestock.households.domain.Role;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface MembershipJpaRepository extends JpaRepository<MembershipEntity, MembershipId> {
  @Query(
      """
      select new dev.homestock.households.domain.Member(
        m.id.userId, u.displayName, m.role, m.joinedAt)
      from MembershipEntity m join MemberNameEntity u on u.id = m.id.userId
      where m.id.householdId = :householdId
      order by
        case m.role when OWNER then 0 when ADMIN then 1 when MEMBER then 2 else 3 end,
        lower(u.displayName), m.id.userId
      """)
  List<Member> members(UUID householdId);

  long countByIdHouseholdIdAndRole(UUID householdId, Role role);
}
