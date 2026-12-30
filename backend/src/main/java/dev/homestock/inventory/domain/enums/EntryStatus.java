package dev.homestock.inventory.domain.enums;

/** Where an entry of the "to buy" list is. The first two are open: people see them. */
public enum EntryStatus {
  TO_BUY,
  /** On its way. */
  ORDERED,
  /** Bought, or arrived. */
  DONE
}
