package dev.homestock.households.adapter.out.persistence.repository;

import dev.homestock.households.adapter.out.persistence.entity.InvitationEntity;
import dev.homestock.households.domain.enums.InvitationStatus;
import dev.homestock.households.domain.model.PendingInvitation;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface InvitationJpaRepository extends JpaRepository<InvitationEntity, UUID> {
  @Query(
      """
      select new dev.homestock.households.domain.model.PendingInvitation(
        i.id, i.email, i.role, u.displayName, i.expiresAt)
      from InvitationEntity i join MemberUserEntity u on u.id = i.invitedBy
      where i.householdId = :householdId and i.status = PENDING and i.expiresAt > :now
      order by i.createdAt desc, i.id desc
      """)
  List<PendingInvitation> usable(UUID householdId, Instant now);

  long countByHouseholdIdAndStatusAndExpiresAtAfter(
      UUID householdId, InvitationStatus status, Instant now);

  Optional<InvitationEntity> findByIdAndHouseholdId(UUID id, UUID householdId);

  Optional<InvitationEntity> findByHouseholdIdAndEmailAndStatus(
      UUID householdId, String email, InvitationStatus status);
}
