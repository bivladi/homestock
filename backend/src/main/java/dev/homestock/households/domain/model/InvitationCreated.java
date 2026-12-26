package dev.homestock.households.domain.model;

import java.util.UUID;

/** An invitation was saved, and its email has to be sent. */
public record InvitationCreated(UUID invitationId) {}
