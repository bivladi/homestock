package dev.homestock.inventory.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.homestock.inventory.domain.enums.ChangeKind;
import dev.homestock.inventory.domain.exception.CannotUndoException;
import dev.homestock.inventory.domain.exception.InvalidEntryException;
import dev.homestock.inventory.domain.exception.NoneLeftException;
import dev.homestock.inventory.domain.exception.NotCountedException;
import dev.homestock.inventory.domain.model.Effect;
import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ItemDetails;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Spec 2.3: what each change does to an item, and what taking it back does. */
class EffectsTest {
  private static final Effect USED_ONE = new Effect(-1, null, null);
  private static final Effect STARTED_WITH_5 = new Effect(5, true, null);
  private static final Effect STOPPED_AT_7 = new Effect(-7, false, null);
  private static final Effect MARKED = new Effect(null, null, true);

  @Test
  void usingTakesAwayWhatIsThere() {
    assertThat(Effects.use(item(8), 1)).isEqualTo(USED_ONE);
    assertThat(item(8).after(USED_ONE).amount()).isEqualTo(7);
    assertThat(Effects.use(item(2), 2).difference()).isEqualTo(-2);
    assertThatThrownBy(() -> Effects.use(item(0), 1)).isInstanceOf(NoneLeftException.class);
    assertThatThrownBy(() -> Effects.use(item(1), 2)).isInstanceOf(NoneLeftException.class);
    assertThatThrownBy(() -> Effects.use(item(null), 1)).isInstanceOf(NotCountedException.class);
  }

  @Test
  void correctingRecordsTheDifference() {
    assertThat(Effects.correct(item(8), 5)).isEqualTo(new Effect(-3, null, null));
    assertThat(Effects.correct(item(8), 8)).isNull();
  }

  @Test
  void countingStartsFromZeroAndStopsAtZero() {
    assertThat(Effects.correct(item(null), 5)).isEqualTo(STARTED_WITH_5);
    assertThat(item(null).after(STARTED_WITH_5).amount()).isEqualTo(5);
    var withNothing = new Effect(0, true, null);
    assertThat(Effects.correct(item(null), 0)).isEqualTo(withNothing);
    assertThat(item(null).after(withNothing).amount()).isZero();

    assertThat(Effects.stopCounting(item(7))).isEqualTo(STOPPED_AT_7);
    assertThat(item(7).after(STOPPED_AT_7).amount()).isNull();
    assertThat(Effects.stopCounting(item(null))).isNull();
  }

  @Test
  void marksOnlyOnce() {
    assertThat(Effects.mark(item(8), true)).isEqualTo(MARKED);
    assertThat(item(8).after(MARKED).runningLow()).isTrue();
    assertThat(item(8).after(MARKED).amount()).isEqualTo(8);
    assertThat(Effects.mark(item(8).after(MARKED), true)).isNull();
    assertThat(Effects.mark(item(8), false)).isNull();
  }

  @Test
  void undoReversesTheDifferenceNotTheAmount() {
    // 8, corrected to 5, one used.
    var undo = undo(item(4), ChangeKind.CORRECTED, new Effect(-3, null, null));
    assertThat(undo).isEqualTo(new Effect(3, null, null));
    assertThat(item(4).after(undo).amount()).isEqualTo(7);
    assertThat(undo(item(7), ChangeKind.USED, USED_ONE).difference()).isEqualTo(1);
  }

  @Test
  void undoStaysInRange() {
    assertCannotUndo(item(9999), ChangeKind.USED, USED_ONE);
    assertCannotUndo(item(1), ChangeKind.CORRECTED, new Effect(3, null, null));
  }

  @Test
  void undoTurnsCountingBack() {
    // Started with 5, one used.
    var stop = undo(item(4), ChangeKind.CORRECTED, STARTED_WITH_5);
    assertThat(stop).isEqualTo(new Effect(-4, false, null));
    assertThat(item(4).after(stop).amount()).isNull();

    var start = undo(item(null), ChangeKind.CORRECTED, STOPPED_AT_7);
    assertThat(start).isEqualTo(new Effect(7, true, null));
    assertThat(item(null).after(start).amount()).isEqualTo(7);
  }

  @Test
  void undoIsRefusedWhenCountingHasChanged() {
    assertCannotUndo(item(null), ChangeKind.USED, USED_ONE);
    assertCannotUndo(item(null), ChangeKind.CORRECTED, STARTED_WITH_5);
    assertCannotUndo(item(5), ChangeKind.CORRECTED, STOPPED_AT_7);
  }

  @Test
  void undoTakesTheMarkBack() {
    var marked = item(null).after(MARKED);
    assertThat(undo(marked, ChangeKind.RUNNING_LOW, MARKED))
        .isEqualTo(new Effect(null, null, false));
    assertCannotUndo(item(null), ChangeKind.RUNNING_LOW, MARKED);
    var unmarked = new Effect(null, null, false);
    assertThat(undo(item(8), ChangeKind.RUNNING_LOW, unmarked).runningLow()).isTrue();
    assertCannotUndo(marked, ChangeKind.RUNNING_LOW, unmarked);
  }

  @Test
  void whatArrivesIsAddedAndTakesTheMarkAway() {
    var received = Effects.receive(item(1), 8);
    assertThat(received).isEqualTo(new Effect(8, null, null));
    assertThat(item(1).after(received).amount()).isEqualTo(9);
    assertThat(Effects.receive(item(1).after(MARKED), 8)).isEqualTo(new Effect(8, null, false));
  }

  @Test
  void whatIsNotCountedArrivesWithoutANumber() {
    var marked = item(null).after(MARKED);
    var received = new Effect(null, null, false);
    assertThat(Effects.receive(marked, null)).isEqualTo(received);
    assertThat(Effects.receive(marked, 8)).isEqualTo(received);
    assertThat(marked.after(received).amount()).isNull();
    assertThat(Effects.receive(item(null), null)).isEqualTo(new Effect(null, null, null));
  }

  @Test
  void aCountedItemNeedsANumberThatFits() {
    for (var wrong : new Integer[] {null, 0, 10000}) {
      assertInvalidQuantity(item(1), wrong);
    }
    assertInvalidQuantity(item(9999), 1);
  }

  @ParameterizedTest
  @EnumSource(names = {"BOUGHT", "ARRIVED"})
  void undoTakesBackWhatArrived(ChangeKind kind) {
    var eight = new Effect(8, null, null);
    assertThat(undo(item(9), kind, eight)).isEqualTo(new Effect(-8, null, null));
    assertCannotUndo(item(5), kind, eight);
    assertCannotUndo(item(null), kind, eight);

    var andMark = new Effect(8, null, false);
    assertThat(undo(item(9), kind, andMark)).isEqualTo(new Effect(-8, null, true));
    // Marked again since then.
    assertThat(undo(item(9).after(MARKED), kind, andMark)).isEqualTo(new Effect(-8, null, null));

    var onlyMark = new Effect(null, null, false);
    assertThat(undo(item(null), kind, onlyMark)).isEqualTo(MARKED);
    var nothing = new Effect(null, null, null);
    assertThat(undo(item(null).after(MARKED), kind, onlyMark)).isEqualTo(nothing);
    assertThat(undo(item(null), kind, nothing)).isEqualTo(nothing);
  }

  @ParameterizedTest
  @EnumSource(names = {"ADDED", "REMOVED", "UNDO"})
  void someChangesCannotBeUndone(ChangeKind kind) {
    assertCannotUndo(item(8), kind, new Effect(1, null, null));
  }

  private static void assertInvalidQuantity(Item item, @Nullable Integer quantity) {
    assertThatThrownBy(() -> Effects.receive(item, quantity))
        .isInstanceOfSatisfying(
            InvalidEntryException.class, e -> assertThat(e.field()).isEqualTo("quantity"));
  }

  private static Effect undo(Item item, ChangeKind kind, Effect effect) {
    return Effects.undo(item, kind, effect);
  }

  private static void assertCannotUndo(Item item, ChangeKind kind, Effect effect) {
    assertThatThrownBy(() -> undo(item, kind, effect)).isInstanceOf(CannotUndoException.class);
  }

  private static Item item(@Nullable Integer amount) {
    return new Item(
        UUID.randomUUID(), new ItemDetails("Milk", null, 2), amount, false, Set.of(), 0);
  }
}
