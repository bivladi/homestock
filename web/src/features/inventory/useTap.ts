import { type QueryClient, useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef, useState } from "react";

import type { Problem } from "../../shared/client";
import { problemMessage } from "../../shared/problems";
import {
  addChange,
  type Change,
  type Item,
  loaded,
  type NewChange,
  refreshAfterChange,
} from "./inventoryCalls";

/** What undoing needs to know about a change. */
export type Undoable = Pick<Change, "id" | "itemId" | "itemName">;

/** What a person reads after a tap. With undo, they can take that change back. */
export type TapNotice = { done?: string; failure?: string; undo?: Undoable };

/** A tap that may have been saved although no answer came. */
type Lost = {
  /** Sent again with the same key, it counts only once. */
  key: string;
  /** What the page showed then. Another amount means that the next tap is a new one. */
  shown: number | undefined;
};

type Tap = {
  change: NewChange;
  itemId: string;
  itemName: string;
  /** What is tapped: the item, or the change to undo. */
  subject: string;
  key: string;
  /** Set when this repeats a tap that got no answer. */
  repeats?: Lost;
  /** For an undo: offered again when it may not have arrived. */
  undo?: Undoable;
};

function withAmount(item: Item, amount: number | undefined): Item {
  const changed = { ...item };
  delete changed.amount;
  return amount === undefined ? changed : { ...changed, amount };
}

/** Shows the amount from the answer at once. Whether it is low now, only the server says. */
async function show(queryClient: QueryClient, householdId: string, change: Change) {
  // What was asked for before the tap must not bring the old amount back.
  await Promise.all([
    queryClient.cancelQueries({ queryKey: loaded.items(householdId) }),
    queryClient.cancelQueries({ queryKey: loaded.item(householdId, change.itemId) }),
  ]);
  queryClient.setQueryData<Item[]>(loaded.items(householdId), (items) =>
    items?.map((item) => (item.id === change.itemId ? withAmount(item, change.amountAfter) : item)),
  );
  queryClient.setQueryData<Item>(
    loaded.item(householdId, change.itemId),
    (item) => item && withAmount(item, change.amountAfter),
  );
}

/** The server may have saved it although it did not say so. */
function mayHaveArrived({ status }: Problem): boolean {
  return status === 0 || status >= 500;
}

/**
 * Using one of something, and undoing. Taps are sent one after the other, so none is lost and the
 * amounts come in order. When one is refused, those on the same item behind it are dropped: the
 * person decided on them before they knew. When there is no answer, all of them are.
 */
export function useTap(householdId: string) {
  const queryClient = useQueryClient();
  const [notice, setNotice] = useState<TapNotice>();
  const waiting = useRef<Tap[]>([]);
  const running = useRef(false);
  const lost = useRef(new Map<string, Lost>());
  const undone = useRef(new Set<string>());

  /** The page of an item has that item; the list has all of them. */
  function shownAmount(itemId: string): number | undefined {
    const item =
      queryClient.getQueryData<Item>(loaded.item(householdId, itemId)) ??
      queryClient
        .getQueryData<Item[]>(loaded.items(householdId))
        ?.find((other) => other.id === itemId);
    return item?.amount;
  }

  useEffect(() => {
    const taps = lost.current;
    // At once and not at the next tap: by then the amount may be back where it was.
    return queryClient.getQueryCache().subscribe(() => {
      for (const [subject, { shown }] of taps) {
        if (shown !== undefined && shownAmount(subject) !== shown) taps.delete(subject);
      }
    });
  });

  async function run() {
    if (running.current) return;
    running.current = true;
    let failure: string | undefined;
    for (let tap = waiting.current.shift(); tap !== undefined; tap = waiting.current.shift()) {
      failure = (await sendTap(tap, failure)) ?? failure;
    }
    running.current = false;
  }

  /** Answers with what went wrong. An earlier failure stays readable when this tap works. */
  async function sendTap(tap: Tap, earlierFailure?: string): Promise<string | undefined> {
    const { change, subject, itemId, key, undo } = tap;
    const answer = await addChange(householdId, key, change);
    let failure: string | undefined;
    if (answer.ok) {
      lost.current.delete(itemId);
      await show(queryClient, householdId, answer.data);
      setNotice({
        ...(earlierFailure === undefined ? {} : { failure: earlierFailure }),
        ...(undo === undefined
          ? {
              done: `Used 1 ${answer.data.itemName}, ${String(answer.data.amountAfter)} left.`,
              undo: answer.data,
            }
          : { done: "Undone." }),
      });
    } else {
      const noAnswer = mayHaveArrived(answer.problem);
      drop((other) => noAnswer || other.subject === subject);
      if (undo !== undefined) undone.current.delete(undo.id);
      if (noAnswer) {
        lost.current.set(subject, {
          key,
          shown: undo === undefined ? shownAmount(itemId) : undefined,
        });
      }
      failure = noAnswer
        ? problemMessage(
            answer.problem.code === "unreachable"
              ? { ...answer.problem, code: "unreachable-try-again" }
              : answer.problem,
          )
        : `${tap.itemName}: ${problemMessage(answer.problem)}`;
      setNotice({ failure, ...(noAnswer && undo !== undefined ? { undo } : {}) });
    }
    refreshAfterChange(queryClient, householdId);
    return failure;
  }

  function drop(isDropped: (tap: Tap) => boolean) {
    for (const { subject, undo, repeats } of waiting.current.filter(isDropped)) {
      if (undo !== undefined) undone.current.delete(undo.id);
      // It was not repeated after all, so the next tap still may be.
      if (repeats !== undefined) lost.current.set(subject, repeats);
    }
    waiting.current = waiting.current.filter((tap) => !isDropped(tap));
  }

  function add(tap: Omit<Tap, "key" | "repeats">) {
    const repeats = lost.current.get(tap.subject);
    // Only this tap repeats the lost one. The next is one more.
    lost.current.delete(tap.subject);
    waiting.current.push({
      ...tap,
      key: repeats?.key ?? crypto.randomUUID(),
      ...(repeats === undefined ? {} : { repeats }),
    });
    void run();
  }

  return {
    notice,
    /** For what else happens on the same page, so that a person reads one thing at a time. */
    say: setNotice,
    use: (item: Item) => {
      add({
        change: { type: "USED", itemId: item.id, quantity: 1 },
        itemId: item.id,
        itemName: item.name,
        subject: item.id,
      });
    },
    undo: (change: Undoable) => {
      // The button stays until the list has loaded again, and nothing is undone twice.
      if (undone.current.has(change.id)) return;
      undone.current.add(change.id);
      add({
        change: { type: "UNDO", changeId: change.id },
        itemId: change.itemId,
        itemName: change.itemName,
        subject: change.id,
        undo: change,
      });
    },
  };
}
