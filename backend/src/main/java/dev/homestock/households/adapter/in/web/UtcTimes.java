package dev.homestock.households.adapter.in.web;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.jspecify.annotations.Nullable;

/** The contract writes times with an offset. Ours is always UTC. */
final class UtcTimes {
  private UtcTimes() {}

  static @Nullable OffsetDateTime utc(@Nullable Instant time) {
    return time == null ? null : time.atOffset(ZoneOffset.UTC);
  }
}
