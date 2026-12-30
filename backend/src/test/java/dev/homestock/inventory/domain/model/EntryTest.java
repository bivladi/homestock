package dev.homestock.inventory.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import dev.homestock.inventory.domain.enums.EntryStatus;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EntryTest {
  /** The clock of Linux is finer than that of macOS, and finer than what the database keeps. */
  @Test
  void theTimeOfAnOrderIsWhatTheDatabaseKeeps() {
    var entry =
        new Entry(
            UUID.randomUUID(), null, "Candles", EntryStatus.TO_BUY, null, null, null, null, 0);
    var ordered =
        entry.ordered(null, UUID.randomUUID(), Instant.parse("2026-12-30T10:00:00.123456789Z"));
    assertThat(ordered.orderedAt()).isEqualTo(Instant.parse("2026-12-30T10:00:00.123456Z"));
  }
}
