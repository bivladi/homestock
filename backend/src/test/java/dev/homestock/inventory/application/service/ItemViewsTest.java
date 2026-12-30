package dev.homestock.inventory.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.homestock.inventory.application.port.in.view.ItemView;
import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ItemDetails;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ItemViewsTest {
  private static final UUID ID = UUID.randomUUID();

  private final ItemViews views = new ItemViewsImpl();

  @Test
  void showsAnItemThatIsLowBecauseOfItsAmount() {
    var item = new Item(ID, new ItemDetails("Toilet paper", "rolls", 4), 3, false, Set.of(), 7);

    assertThat(views.view(item))
        .isEqualTo(new ItemView(ID, "Toilet paper", "rolls", 3, 4, true, false, List.of(), 7));
  }

  @Test
  void anItemThatIsNotCountedHasNoAmount() {
    var item = new Item(ID, new ItemDetails("Salt", null, 2), null, true, Set.of(), 0);

    assertThat(views.view(item))
        .isEqualTo(new ItemView(ID, "Salt", null, null, 2, true, true, List.of(), 0));
  }

  @Test
  void placesAreInTheSameOrderEveryTime() {
    var first = UUID.fromString("00000000-0000-7000-8000-000000000001");
    var second = UUID.fromString("00000000-0000-7000-8000-000000000002");
    var third = UUID.fromString("00000000-0000-7000-8000-000000000003");
    var places = new LinkedHashSet<>(List.of(third, first, second));
    var item = new Item(ID, new ItemDetails("Soap", null, 2), 5, false, places, 0);

    assertThat(views.view(item).placeIds()).containsExactly(first, second, third);
  }
}
