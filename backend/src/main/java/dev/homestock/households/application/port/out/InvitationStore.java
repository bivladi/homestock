package dev.homestock.households.application.port.out;

import dev.homestock.households.domain.enums.Role;
import dev.homestock.households.domain.model.EmailAddress;
import dev.homestock.households.domain.model.Invitation;
import dev.homestock.households.domain.model.InvitationDetails;
import dev.homestock.households.domain.model.PendingInvitation;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Keeps invitations. Every call needs a running transaction, and a change needs the household
 * locked first ({@link HouseholdStore#lock}).
 */
public interface InvitationStore {
  /** Saves a new pending invitation. The household must have no other one to this address. */
  Invitation add(
      UUID householdId, EmailAddress email, Role role, UUID invitedBy, Instant expiresAt);

  /** Pending invitations that have not expired, newest first. */
  List<PendingInvitation> usable(UUID householdId, Instant now);

  long countUsable(UUID householdId, Instant now);

  /** The household's invitation with this id, whatever became of it. */
  Optional<Invitation> find(UUID householdId, UUID invitationId);

  /** The pending invitation to this address, even if it has expired. */
  Optional<Invitation> findPending(UUID householdId, EmailAddress email);

  void revoke(UUID invitationId);

  void accept(UUID invitationId);

  Optional<InvitationDetails> details(UUID invitationId);

  /** The invitation whose latest email had the token with this hash. */
  Optional<InvitationDetails> details(byte[] tokenHash);

  /**
   * The household of that invitation, to lock it before reading the invitation. Reading the
   * invitation twice in one transaction would return the first result again.
   */
  Optional<UUID> householdOf(byte[] tokenHash);

  /**
   * Replaces the hash of the token in the link, so an earlier link stops working. Needs no lock on
   * the household.
   *
   * @return false when the invitation is no longer pending
   */
  boolean storeTokenHash(UUID invitationId, byte[] hash);

  /** For deleting the household. */
  void removeAll(UUID householdId);
}
