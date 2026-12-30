package dev.homestock.identity.application.port.in.view;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.modulith.NamedInterface;

/**
 * The person who is signed in. Their email is for themselves only: other members do not see it.
 *
 * @param emailVerified whether the identity provider has checked that the address is theirs
 * @param client the application that calls on their behalf, such as homestock-bff
 */
@NamedInterface("current-user")
public record SignedInUser(
    UUID id, String name, @Nullable String email, boolean emailVerified, String client) {}
