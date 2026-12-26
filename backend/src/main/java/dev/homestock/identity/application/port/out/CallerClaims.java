package dev.homestock.identity.application.port.out;

import org.jspecify.annotations.Nullable;

/** What the identity provider says about the caller. Issuer and subject together name a person. */
public record CallerClaims(
    String issuer,
    String subject,
    @Nullable String name,
    @Nullable String email,
    boolean emailVerified,
    String client) {}
