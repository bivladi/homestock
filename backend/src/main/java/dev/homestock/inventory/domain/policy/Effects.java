package dev.homestock.inventory.domain.policy;

import dev.homestock.inventory.domain.enums.ChangeKind;
import dev.homestock.inventory.domain.exception.CannotUndoException;
import dev.homestock.inventory.domain.exception.InvalidChangeException;
import dev.homestock.inventory.domain.exception.InvalidEntryException;
import dev.homestock.inventory.domain.exception.NoneLeftException;
import dev.homestock.inventory.domain.exception.NotCountedException;
import dev.homestock.inventory.domain.model.Effect;
import dev.homestock.inventory.domain.model.Item;
import dev.homestock.inventory.domain.model.ItemDetails;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** What people's changes do to an item, and what undoing them does (spec 2.3). */
public final class Effects {
  private Effects() {}

  public static Effect use(Item item, int quantity) {
    if (quantity == 0 || !ItemDetails.isInRange(quantity)) {
      throw new InvalidChangeException("quantity", "The quantity must be from 1 to 9999.");
    }
    var amount = item.amount();
    if (amount == null) {
      throw new NotCountedException();
    }
    if (amount < quantity) {
      throw new NoneLeftException();
    }
    return new Effect(-quantity, null, null);
  }

  /** Sets what is really there, and starts counting if needed. Null when that changes nothing. */
  public static @Nullable Effect correct(Item item, int amount) {
    var before = item.amount();
    if (before == null) {
      return new Effect(amount, true, null);
    }
    return before == amount ? null : new Effect(amount - before, null, null);
  }

  /** Null when the item is not counted anyway. */
  public static @Nullable Effect stopCounting(Item item) {
    var amount = item.amount();
    return amount == null ? null : new Effect(-amount, false, null);
  }

  /** Null when the item has, or lacks, the mark already. */
  public static @Nullable Effect mark(Item item, boolean runningLow) {
    return item.runningLow() == runningLow ? null : new Effect(null, null, runningLow);
  }

  /**
   * Adds what was bought or arrived. The item is no longer running low then.
   *
   * @param quantity needed only when the item is counted
   */
  public static Effect receive(Item item, @Nullable Integer quantity) {
    var amount = item.amount();
    var received = ShoppingRules.quantity(item, quantity);
    if (amount != null && received != null && !ItemDetails.isInRange(amount + received)) {
      throw new InvalidEntryException("quantity", "There can be at most 9999 of an item.");
    }
    return new Effect(received, null, item.runningLow() ? false : null);
  }

  /**
   * Reverses a change, whatever happened after it.
   *
   * @throws CannotUndoException when the item is no longer as such a change leaves it
   */
  public static Effect undo(Item item, ChangeKind kind, Effect effect) {
    return switch (kind) {
      case USED, CORRECTED -> undoAmount(item, effect);
      case RUNNING_LOW -> undoMark(item, effect);
      case BOUGHT, ARRIVED -> undoReceived(item, effect);
      case ADDED, REMOVED, UNDO -> throw new CannotUndoException();
    };
  }

  private static Effect undoAmount(Item item, Effect effect) {
    var amount = item.amount();
    int difference = Objects.requireNonNull(effect.difference(), "changed no amount");
    if (Boolean.FALSE.equals(effect.counting())) {
      if (amount != null) {
        throw new CannotUndoException();
      }
      return new Effect(-difference, true, null);
    }
    if (amount == null) {
      throw new CannotUndoException();
    }
    if (Boolean.TRUE.equals(effect.counting())) {
      return new Effect(-amount, false, null);
    }
    if (!ItemDetails.isInRange(amount - difference)) {
      throw new CannotUndoException();
    }
    return new Effect(-difference, null, null);
  }

  /** The mark comes back too. When somebody has set it again meanwhile, it just stays. */
  private static Effect undoReceived(Item item, Effect effect) {
    var difference = effect.difference();
    if (difference != null) {
      var amount = item.amount();
      if (amount == null || !ItemDetails.isInRange(amount - difference)) {
        throw new CannotUndoException();
      }
      difference = -difference;
    }
    var marks = Boolean.FALSE.equals(effect.runningLow()) && !item.runningLow();
    return new Effect(difference, null, marks ? true : null);
  }

  private static Effect undoMark(Item item, Effect effect) {
    boolean marked = Objects.requireNonNull(effect.runningLow(), "changed no mark");
    if (item.runningLow() != marked) {
      throw new CannotUndoException();
    }
    return new Effect(null, null, !marked);
  }
}
