package dev.homestock.households.application.port.in.view;

import dev.homestock.households.domain.enums.Role;
import java.util.UUID;

/**
 * A household in a person's list, with what waits for them there.
 *
 * @param toBuy how many things are to buy
 */
public record HouseholdSummaryView(UUID id, String name, Role role, int toBuy) {}
