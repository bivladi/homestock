package dev.homestock.inventory.application.port.in.command;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** What a person adds to the "to buy" list: either an item or a text. */
public record AddEntry(@Nullable UUID itemId, @Nullable String text) {}
