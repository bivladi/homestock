package dev.homestock.inventory.application.port.in.view;

import java.util.List;

/**
 * A part of the activity, newest first.
 *
 * @param more whether there are older changes
 */
public record ChangePageView(List<ChangeView> changes, boolean more) {}
