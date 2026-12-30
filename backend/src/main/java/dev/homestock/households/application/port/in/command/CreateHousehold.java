package dev.homestock.households.application.port.in.command;

/**
 * A household that a person wants to have.
 *
 * @param timezone a region, such as Europe/Berlin
 * @param currency an ISO 4217 code, such as EUR
 */
public record CreateHousehold(String name, String timezone, String currency) {}
