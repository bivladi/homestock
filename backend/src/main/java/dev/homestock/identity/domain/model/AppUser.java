package dev.homestock.identity.domain.model;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A person, with our own id. The issuer and subject link it to the identity provider. */
public record AppUser(
    UUID id, String issuer, String subject, String displayName, @Nullable String email) {}
