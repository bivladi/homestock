package dev.homestock.inventory.adapter.out.persistence.entity;

import java.util.UUID;

/** What the query for the number of things to buy returns. */
public record ToBuyCount(UUID householdId, long toBuy) {}
