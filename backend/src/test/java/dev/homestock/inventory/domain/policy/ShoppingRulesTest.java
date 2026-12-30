package dev.homestock.inventory.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.inventory.domain.enums.ChangeKind;
import dev.homestock.inventory.domain.enums.EntryStatus;
import dev.homestock.inventory.domain.enums.Upkeep;
import dev.homestock.inventory.domain.exception.InvalidEntryException;
import dev.homestock.inventory.domain.model.Entry;
import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ItemDetails;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Spec 2.4: when something is on the "to buy" list, and what the app suggests. */
class ShoppingRulesTest {
  private static final UUID BEN = UUID.randomUUID();
  private static final Item LOW = item(1, 2);
  private static final Item FINE = item(5, 2);

  private static final Entry BY_APP = entry(EntryStatus.TO_BUY, null, null);
  private static final Entry BY_BEN = entry(EntryStatus.TO_BUY, BEN, null);
  private static final Entry ORDER = entry(EntryStatus.ORDERED, null, 8);

  @Test
  void aLowItemIsOnTheListOnce() {
    assertThat(ShoppingRules.upkeep(LOW, null)).isEqualTo(Upkeep.ADD);
    assertThat(ShoppingRules.upkeep(LOW, BY_APP)).isEqualTo(Upkeep.KEEP);
    assertThat(ShoppingRules.upkeep(LOW, BY_BEN)).isEqualTo(Upkeep.KEEP);
    assertThat(ShoppingRules.upkeep(LOW, ORDER)).isEqualTo(Upkeep.KEEP);
  }

  @Test
  void onlyWhatTheAppAddedDisappearsByItself() {
    assertThat(ShoppingRules.upkeep(FINE, null)).isEqualTo(Upkeep.KEEP);
    assertThat(ShoppingRules.upkeep(FINE, BY_APP)).isEqualTo(Upkeep.REMOVE);
    assertThat(ShoppingRules.upkeep(FINE, BY_BEN)).isEqualTo(Upkeep.KEEP);
    assertThat(ShoppingRules.upkeep(FINE, ORDER)).isEqualTo(Upkeep.KEEP);
  }

  @ParameterizedTest
  @CsvSource({"1, 4, 3", "5, 4, 1", "0, 0, 1", "0, 9999, 9999"})
  void suggestsWhatIsMissing(int amount, int minimum, int suggested) {
    assertThat(ShoppingRules.suggestion(item(amount, minimum), BY_APP)).isEqualTo(suggested);
  }

  @Test
  void suggestsWhatWasOrdered() {
    assertThat(ShoppingRules.suggestion(item(1, 4), ORDER)).isEqualTo(8);
    // Ordered while it was not counted.
    var withoutNumber = entry(EntryStatus.ORDERED, null, null);
    assertThat(ShoppingRules.suggestion(item(1, 4), withoutNumber)).isEqualTo(3);
    assertThat(ShoppingRules.suggestion(item(null, 4), ORDER)).isNull();
  }

  @Test
  void aQuantityIsForCountedItemsOnly() {
    assertThat(ShoppingRules.quantity(LOW, 8)).isEqualTo(8);
    assertThat(ShoppingRules.quantity(item(null, 2), 8)).isNull();
    assertThat(ShoppingRules.quantity(null, 8)).isNull();
    for (var wrong : new Integer[] {null, 0, -1, 10000}) {
      assertThatThrownBy(() -> ShoppingRules.quantity(LOW, wrong))
          .isInstanceOfSatisfying(
              InvalidEntryException.class, e -> assertThat(e.field()).isEqualTo("quantity"));
    }
  }

  @Test
  void whatIsLowOrOrderedCannotBeRemoved() {
    assertThat(ShoppingRules.removable(FINE, BY_BEN)).isTrue();
    assertThat(ShoppingRules.removable(null, BY_BEN)).isTrue();
    assertThat(ShoppingRules.removable(LOW, BY_BEN)).isFalse();
    assertThat(ShoppingRules.removable(FINE, ORDER)).isFalse();
    assertThat(ShoppingRules.removable(null, ORDER)).isFalse();
    assertThat(ShoppingRules.removable(FINE, entry(EntryStatus.DONE, BEN, null))).isFalse();
  }

  @Test
  void undoingAnArrivalBringsTheOrderBack() {
    var done = entry(EntryStatus.DONE, null, 8);
    assertThat(ShoppingRules.reopens(done, ChangeKind.ARRIVED, null)).isTrue();
    assertThat(ShoppingRules.reopens(done, ChangeKind.ARRIVED, BY_APP)).isTrue();
    assertThat(ShoppingRules.reopens(done, ChangeKind.ARRIVED, BY_BEN)).isFalse();
    assertThat(ShoppingRules.reopens(done, ChangeKind.ARRIVED, ORDER)).isFalse();
  }

  @Test
  void undoingBoughtBringsBackWhatAPersonAdded() {
    var byBen = entry(EntryStatus.DONE, BEN, 8);
    assertThat(ShoppingRules.reopens(byBen, ChangeKind.BOUGHT, null)).isTrue();
    assertThat(ShoppingRules.reopens(byBen, ChangeKind.BOUGHT, BY_APP)).isTrue();
    assertThat(ShoppingRules.reopens(byBen, ChangeKind.BOUGHT, ORDER)).isFalse();
    var byApp = entry(EntryStatus.DONE, null, 8);
    assertThat(ShoppingRules.reopens(byApp, ChangeKind.BOUGHT, null)).isFalse();
  }

  private static Item item(@Nullable Integer amount, int minimum) {
    return new Item(
        UUID.randomUUID(), new ItemDetails("Milk", null, minimum), amount, false, Set.of(), 0);
  }

  private static Entry entry(
      EntryStatus status, @Nullable UUID addedBy, @Nullable Integer quantity) {
    var orderedBy = status == EntryStatus.ORDERED ? BEN : null;
    return new Entry(
        UUID.randomUUID(), UUID.randomUUID(), null, status, quantity, addedBy, orderedBy, null, 0);
  }
}
