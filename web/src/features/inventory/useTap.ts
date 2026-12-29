import { type QueryClient, useQueryClient } from "@tanstack/react-query";
import { useRef, useState } from "react";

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

/** What a person reads after a tap. With undo, they can take that change back. */
export type TapNotice = { text: string; failed: boolean; undo?: Change };

type Tap = {
  change: NewChange;
  /** The same tap again, if no answer came, has the same id here and gets the same key. */
  subject: string;
  /** What the person saw when they tapped. */
  seen: string;
  /** For an undo: offered again when it may not have arrived. */
  undo?: Change;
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
 * amounts come in order. When one is refused, those behind it are dropped: the person decided on
 * them before they knew.
 */
export function useTap(householdId: string) {
  const queryClient = useQueryClient();
  const [notice, setNotice] = useState<TapNotice>();
  const waiting = useRef<Tap[]>([]);
  const running = useRef(false);
  const unanswered = useRef(new Map<string, { seen: string; key: string }>());

  async function run() {
    if (running.current) return;
    running.current = true;
    for (let tap = waiting.current.shift(); tap !== undefined; tap = waiting.current.shift()) {
      await sendTap(tap);
    }
    running.current = false;
  }

  async function sendTap({ change, subject, seen, undo }: Tap) {
    const earlier = unanswered.current.get(subject);
    // Another amount on the screen means that this is a new tap, not the lost one again.
    const key = earlier?.seen === seen ? earlier.key : crypto.randomUUID();
    const answer = await addChange(householdId, key, change);
    if (answer.ok) {
      unanswered.current.delete(subject);
      unanswered.current.delete(answer.data.itemId);
      await show(queryClient, householdId, answer.data);
      setNotice(
        undo === undefined
          ? {
              text: `Used 1 ${answer.data.itemName}, ${String(answer.data.amountAfter)} left.`,
              failed: false,
              undo: answer.data,
            }
          : { text: "Undone.", failed: false },
      );
    } else {
      waiting.current = [];
      const lost = mayHaveArrived(answer.problem);
      if (lost) unanswered.current.set(subject, { seen, key });
      else unanswered.current.delete(subject);
      const problem =
        answer.problem.code === "unreachable"
          ? { ...answer.problem, code: "unreachable-try-again" }
          : answer.problem;
      setNotice({
        text: problemMessage(problem),
        failed: true,
        ...(lost && undo !== undefined ? { undo } : {}),
      });
    }
    refreshAfterChange(queryClient, householdId);
  }

  return {
    notice,
    use: (item: Item) => {
      waiting.current.push({
        change: { type: "USED", itemId: item.id, quantity: 1 },
        subject: item.id,
        seen: String(item.amount),
      });
      void run();
    },
    undo: (change: Change) => {
      waiting.current.push({
        change: { type: "UNDO", changeId: change.id },
        subject: change.id,
        seen: "",
        undo: change,
      });
      void run();
    },
  };
}
