package dev.homestock.households.application.port.in.command;

import org.jspecify.annotations.Nullable;

/**
 * What a person changes about a household. Null leaves a value as it is.
 *
 * @param version the one this is based on
 */
public record ChangeHousehold(
    long version, @Nullable String name, @Nullable String timezone, @Nullable String currency) {}
