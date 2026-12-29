package dev.homestock.inventory.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.inventory.domain.exception.InvalidItemException;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ItemDetailsTest {
  @ParameterizedTest
  @ValueSource(ints = {-1, 10000})
  void refusesNumbersOutOfRange(int number) {
    assertRefused(() -> new ItemDetails("Milk", null, number), "minimum");
    assertRefused(() -> newItem(number), "amount");
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 9999})
  void acceptsTheEndsOfTheRange(int number) {
    assertThat(new ItemDetails("Milk", null, number).minimum()).isEqualTo(number);
    assertThat(newItem(number).amount()).isEqualTo(number);
  }

  @Test
  void checksTheName() {
    assertThat(new ItemDetails(" " + "🧻".repeat(80), null, 2).name()).isEqualTo("🧻".repeat(80));
    assertRefused(() -> new ItemDetails("🧻".repeat(81), null, 2), "name");
    assertRefused(() -> new ItemDetails("a\nb", null, 2), "name");
  }

  @Test
  void checksTheUnit() {
    assertThat(new ItemDetails("Milk", " l ", 2).unit()).isEqualTo("l");
    assertThat(new ItemDetails("Milk", "  ", 2).unit()).isNull();
    assertThat(new ItemDetails("Milk", "a".repeat(20), 2).unit()).hasSize(20);
    assertRefused(() -> new ItemDetails("Milk", "a".repeat(21), 2), "unit");
    assertRefused(() -> new ItemDetails("Milk", "a\tb", 2), "unit");
  }

  @ParameterizedTest
  @CsvSource({
    "1, 2, false, true",
    "2, 2, false, false",
    "0, 0, false, false",
    "0, 1, false, true",
    ", 2, false, false",
    "9, 2, true, true",
    ", 2, true, true"
  })
  void isLowBelowTheMinimumOrWhenMarked(
      @Nullable Integer amount, int minimum, boolean marked, boolean low) {
    var details = new ItemDetails("Milk", null, minimum);
    var item = new Item(UUID.randomUUID(), details, amount, marked, Set.of(), 0);
    assertThat(item.low()).isEqualTo(low);
  }

  private static NewItem newItem(int amount) {
    return new NewItem(new ItemDetails("Milk", null, 2), amount, Set.of());
  }

  private static void assertRefused(Runnable create, String field) {
    assertThatThrownBy(create::run)
        .isInstanceOfSatisfying(
            InvalidItemException.class, e -> assertThat(e.field()).isEqualTo(field));
  }
}
