package dev.homestock.inventory.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.homestock.inventory.application.port.in.view.EntryView;
import dev.homestock.inventory.domain.enums.EntryStatus;
import dev.homestock.inventory.domain.model.Entry;
import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ItemDetails;
import dev.homestock.inventory.domain.model.ListEntry;
import dev.homestock.inventory.domain.model.NamedEntry;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EntryViewsTest {
  private static final UUID ID = UUID.randomUUID();
  private static final UUID ANNA = UUID.randomUUID();

  private final EntryViews views = new EntryViewsImpl();

  @Test
  void showsAnOrderedItem() {
    var itemId = UUID.randomUUID();
    var changeId = UUID.randomUUID();
    var at = Instant.parse("2026-12-30T10:15:30.123456Z");
    var item = new Item(itemId, new ItemDetails("Soap", "bars", 4), 1, false, Set.of(), 9);
    var entry = new Entry(ID, itemId, null, EntryStatus.ORDERED, 6, ANNA, ANNA, at, 3);
    var listed = new ListEntry(new NamedEntry(entry, "Anna", "Ben", changeId), item);

    assertThat(views.view(listed))
        .isEqualTo(
            new EntryView(
                ID,
                EntryStatus.ORDERED,
                "Soap",
                itemId,
                "bars",
                1,
                4,
                true,
                6,
                6,
                "Anna",
                "Ben",
                at,
                false,
                changeId,
                3));
  }

  /** Nothing of an item, and above all no minimum of 0. */
  @Test
  void aTextHasNoValuesOfAnItem() {
    var entry =
        new Entry(ID, null, "Birthday candles", EntryStatus.TO_BUY, null, ANNA, null, null, 0);
    var listed = new ListEntry(new NamedEntry(entry, "Anna", null, null), null);

    assertThat(views.view(listed))
        .isEqualTo(
            new EntryView(
                ID,
                EntryStatus.TO_BUY,
                "Birthday candles",
                null,
                null,
                null,
                null,
                false,
                null,
                null,
                "Anna",
                null,
                null,
                true,
                null,
                0));
  }
}
