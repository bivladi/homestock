package dev.homestock.households.domain.enums;

/** What became of an invitation. One that has expired stays PENDING. */
public enum InvitationStatus {
  PENDING,
  ACCEPTED,
  REVOKED
}
