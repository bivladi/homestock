package dev.homestock.households.domain.model;

/**
 * A household in a person's list, with what waits for them there.
 *
 * @param toBuy how many things are to buy
 */
public record HouseholdOverview(HouseholdSummary household, int toBuy) {}
