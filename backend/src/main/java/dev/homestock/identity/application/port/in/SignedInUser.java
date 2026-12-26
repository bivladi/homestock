package dev.homestock.identity.application.port.in;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The person who is signed in. Their email is for themselves only: other members do not see it.
 *
 * @param emailVerified whether the identity provider has checked that the address is theirs
 * @param client the application that calls on their behalf, such as homestock-bff
 */
public record SignedInUser(
    UUID id, String name, @Nullable String email, boolean emailVerified, String client) {}
