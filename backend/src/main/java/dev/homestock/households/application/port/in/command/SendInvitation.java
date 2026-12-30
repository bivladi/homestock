package dev.homestock.households.application.port.in.command;

import dev.homestock.households.domain.enums.Role;

/** Whom a person invites, and as what. */
public record SendInvitation(String email, Role role) {}
