package dev.homestock.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.TestApi;
import dev.homestock.TestApi.Answer;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

/** Spec 2.4 and 3.2: low items appear on the list, and leave it, by themselves. */
class ShoppingListUpkeepIntegrationTest extends InventoryTest {
  private static final Map<String, Object> BY_APP = Map.of("status", "TO_BUY");

  @Test
  void aNewItemThatIsLowIsOnTheList() {
    var low = newItem("{'name': 'Milk', 'amount': 1}");
    assertThat(entriesOf(low)).containsExactly(BY_APP);
    var fine = newItem("{'name': 'Tea', 'amount': 2}");
    assertThat(entriesOf(fine)).isEmpty();
  }

  @Test
  void usingAndUndoingKeepTheListRight() {
    var item = newItem("{'name': 'Milk', 'amount': 3}");
    use(member, item);
    assertThat(entriesOf(item)).isEmpty();
    var toOne = use(member, item);
    assertThat(entriesOf(item)).containsExactly(BY_APP);
    var toNone = use(member, item);
    assertThat(entriesOf(item)).hasSize(1);
    undo(toNone);
    assertThat(entriesOf(item)).hasSize(1);
    undo(toOne);
    assertThat(entriesOf(item)).isEmpty();
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "{'name': 'Milk', 'amount': 5} | {'version': 0, 'amount': 1} | {'version': 0, 'amount': 5}",
        "{'name': 'Milk', 'amount': 5} | {'version': 0, 'amount': 1}"
            + " | {'version': 0, 'counted': false}",
        "{'name': 'Milk', 'amount': 5} | {'version': 0, 'minimum': 6} | {'version': 1, 'minimum': 5}",
        "{'name': 'Oil'} | {'version': 0, 'runningLow': true} | {'version': 1, 'runningLow': false}",
      })
  void everyWayToBecomeLowCounts(String added, String low, String fine) {
    var item = newItem(added);
    patch(member, "/items/" + item, json(low));
    assertThat(entriesOf(item)).containsExactly(BY_APP);
    patch(member, "/items/" + item, json(fine));
    assertThat(entriesOf(item)).isEmpty();
  }

  @Test
  void aRemovedItemLeavesTheList() {
    var toBuy = newItem("{'name': 'Milk', 'amount': 1}");
    var ordered = newItem("{'name': 'Tea', 'amount': 1}");
    jdbc.sql(
            """
            update shopping_list_entry
            set status = 'ORDERED', ordered_by = ?, ordered_at = now() where item_id = ?
            """)
        .params(api.userId(member), ordered)
        .update();
    delete(member, "/items/" + toBuy);
    delete(member, "/items/" + ordered);
    assertThat(entriesOf(toBuy)).isEmpty();
    assertThat(entriesOf(ordered)).isEmpty();
  }

  @Test
  void twoPeopleWhoMakeItLowTogetherAddItOnce() throws Exception {
    var item = newItem("{'name': 'Milk', 'amount': 3}");
    TestApi.atOnce(() -> use(member, item), () -> use(admin, item));
    assertThat(entriesOf(item)).containsExactly(BY_APP);
  }

  /** The last line of defence, should Java have a bug. */
  @Test
  void theDatabaseRefusesWhatCannotBe() {
    var item = newItem("{'name': 'Milk', 'amount': 1}");
    assertThatThrownBy(() -> insert("item_id", "'" + item + "'"))
        .isInstanceOf(DuplicateKeyException.class);
    insert("text", "'Candles'");
    for (var wrong :
        List.of(
            List.of("text, status", "'Candles', 'LOST'"),
            List.of("text, status", "'Candles', 'ORDERED'"),
            List.of("text, quantity", "'Candles', 0"),
            List.of("text, item_id", "'Candles', '" + item + "'"),
            List.of("status", "'TO_BUY'"))) {
      assertThatThrownBy(() -> insert(wrong.get(0), wrong.get(1)))
          .as(wrong.toString())
          .isInstanceOf(DataIntegrityViolationException.class);
    }
  }

  private void insert(String columns, String values) {
    jdbc.sql(
            "insert into shopping_list_entry (household_id, %s) values (?, %s)"
                .formatted(columns, values))
        .param(household)
        .update();
  }

  /** Without ids, versions and nulls. */
  private List<Map<String, Object>> entriesOf(UUID item) {
    return jdbc
        .sql(
            """
            select status, quantity, added_by, ordered_by from shopping_list_entry
            where item_id = ? order by id
            """)
        .param(item)
        .query()
        .listOfRows()
        .stream()
        .map(row ->
            row.entrySet().stream()
                .filter(column -> column.getValue() != null)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)))
        .toList();
  }

  private void undo(Answer change) {
    idOf(undo(member, idOf(change)));
  }
}
