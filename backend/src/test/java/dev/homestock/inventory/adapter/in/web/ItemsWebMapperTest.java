package dev.homestock.inventory.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.homestock.contract.ItemChanges;
import dev.homestock.contract.NewItem;
import dev.homestock.inventory.application.port.in.command.AddItem;
import dev.homestock.inventory.application.port.in.command.ChangeItem;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ItemsWebMapperTest {
  private final ItemsWebMapper mapper = new ItemsWebMapperImpl();

  /** Left out means "stays as it is". */
  @Test
  void whatWasLeftOutStaysNull() {
    var changes = new ItemChanges(3L, null, null, null, null, null, null, null);

    assertThat(mapper.change(changes))
        .isEqualTo(new ChangeItem(3, null, null, null, null, null, null, null));
    assertThat(mapper.add(new NewItem("Soap", null, null, null, null)))
        .isEqualTo(new AddItem("Soap", null, null, null, null));
  }

  /** An empty list takes the item out of all places. */
  @Test
  void anEmptyListOfPlacesStaysEmpty() {
    var changes = new ItemChanges(3L, null, null, null, List.of(), null, null, null);

    assertThat(mapper.change(changes).placeIds()).isEmpty();
  }

  /** The service refuses it, so it must arrive there. */
  @Test
  void aPlaceThatIsNullIsPassedOn() {
    var places = Arrays.asList(UUID.randomUUID(), null);

    assertThat(mapper.add(new NewItem("Soap", null, null, null, places)).placeIds())
        .isEqualTo(places);
  }
}
