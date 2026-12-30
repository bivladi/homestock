package dev.homestock.inventory.domain.enums;

/** What happened to an item. */
public enum ChangeKind {
  ADDED,
  USED,
  /** A person said how much is really there, or started or stopped counting. */
  CORRECTED,
  /** The mark "running low" was set or taken away. */
  RUNNING_LOW,
  /** Came home without being ordered. */
  BOUGHT,
  /** An order came. */
  ARRIVED,
  UNDO,
  REMOVED
}
