package dev.homestock.households.adapter.out.persistence;

import dev.homestock.households.adapter.out.persistence.entity.InvitationEntity;
import dev.homestock.households.adapter.out.persistence.entity.InvitationRow;
import dev.homestock.households.adapter.out.persistence.repository.InvitationJpaRepository;
import dev.homestock.households.application.port.out.InvitationStore;
import dev.homestock.households.domain.enums.InvitationStatus;
import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.model.EmailAddress;
import dev.homestock.households.domain.model.Invitation;
import dev.homestock.households.domain.model.InvitationDetails;
import dev.homestock.households.domain.model.PendingInvitation;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
class InvitationPersistenceAdapter implements InvitationStore {
  private final InvitationJpaRepository invitations;

  InvitationPersistenceAdapter(InvitationJpaRepository invitations) {
    this.invitations = invitations;
  }

  @Override
  public Invitation add(
      UUID householdId, EmailAddress email, Role role, UUID invitedBy, Instant expiresAt) {
    return invitations
        .save(new InvitationEntity(householdId, email, role, invitedBy, expiresAt))
        .toDomain();
  }

  @Override
  public List<PendingInvitation> usable(UUID householdId, Instant now) {
    return invitations.usable(householdId, now);
  }

  @Override
  public long countUsable(UUID householdId, Instant now) {
    return invitations.countByHouseholdIdAndStatusAndExpiresAtAfter(
        householdId, InvitationStatus.PENDING, now);
  }

  @Override
  public Optional<Invitation> find(UUID householdId, UUID invitationId) {
    return invitations
        .findByIdAndHouseholdId(invitationId, householdId)
        .map(InvitationEntity::toDomain);
  }

  @Override
  public Optional<Invitation> findPending(UUID householdId, EmailAddress email) {
    return invitations
        .findByHouseholdIdAndEmailAndStatus(householdId, email.value(), InvitationStatus.PENDING)
        .map(InvitationEntity::toDomain);
  }

  @Override
  public void revoke(UUID invitationId) {
    invitations
        .findById(invitationId)
        .ifPresent(invitation -> invitation.changeStatus(InvitationStatus.REVOKED));
    // Written now: a new invitation to the same address would break the unique index otherwise.
    invitations.flush();
  }

  @Override
  public void accept(UUID invitationId) {
    invitations
        .findById(invitationId)
        .ifPresent(invitation -> invitation.changeStatus(InvitationStatus.ACCEPTED));
  }

  @Override
  public Optional<InvitationDetails> details(byte[] tokenHash) {
    return invitations.detailsByTokenHash(tokenHash).map(InvitationRow::toDomain);
  }

  @Override
  public Optional<UUID> householdOf(byte[] tokenHash) {
    return invitations.householdOf(tokenHash);
  }

  @Override
  public Optional<InvitationDetails> details(UUID invitationId) {
    return invitations.details(invitationId).map(InvitationRow::toDomain);
  }

  @Override
  public boolean storeTokenHash(UUID invitationId, byte[] hash) {
    return invitations.storeTokenHash(invitationId, hash) == 1;
  }

  @Override
  public void removeAll(UUID householdId) {
    invitations.deleteAllOf(householdId);
  }
}
