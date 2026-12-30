import { useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef, useState } from "react";

import { byName } from "../../shared/byName";
import { mayChangeAmounts, mayChangeItems } from "../../shared/permissions";
import { problemMessage } from "../../shared/problems";
import { failureMessage } from "../../shared/queries";
import { AddEntry } from "./AddEntry";
import { type EntryAction, EntryRow } from "./EntryRow";
import { type Entry, type Household, removeEntry } from "./inventoryCalls";
import { Notice } from "./Notice";
import { showEntries, useEntries } from "./useEntries";
import { refusal, useEntryPatch } from "./useEntryPatch";
import { type TapNotice, useTap } from "./useTap";

const STATUS: Record<EntryAction, Entry["status"]> = {
  Ordered: "ORDERED",
  Bought: "DONE",
  Arrived: "DONE",
  "Put back": "TO_BUY",
};

/** The entry as it was when its field opened. */
type Open = { entryId: string; status: Entry["status"]; action: EntryAction };

/** The tab "To buy": what to get, and what is on its way. */
export function ToBuy({ household }: { household: Household }) {
  const queryClient = useQueryClient();
  const entries = useEntries(household.id);
  const { patch, refresh } = useEntryPatch(household.id);
  const { notice, say, undo } = useTap(household.id);
  const [open, setOpen] = useState<Open>();
  const arriving = useRef(false);
  const removing = useRef(new Set<string>());
  const section = useRef<HTMLElement>(null);
  const heading = useRef<HTMLHeadingElement>(null);
  const field = useRef<HTMLInputElement>(null);
  // Finds what gets the focus once its element is gone from the page.
  const focusNext = useRef<() => HTMLElement | null | undefined>(undefined);
  const mayChange = mayChangeAmounts(household.role);

  const all = entries.data ?? [];
  const toBuy = byName(all.filter(({ status }) => status === "TO_BUY"));
  const onItsWay = all
    .filter(({ status }) => status === "ORDERED")
    .toSorted((a, b) => (a.orderedAt ?? "").localeCompare(b.orderedAt ?? ""));

  // After every render, because the answer and the list come at different times.
  useEffect(() => {
    if (focusNext.current === undefined || document.activeElement !== document.body) return;
    const next = focusNext.current() ?? heading.current;
    focusNext.current = undefined;
    // Without scrolling: the next thing to tap is where the person looks.
    next?.focus({ preventScroll: true });
  });

  /**
   * Some browsers do not focus a button that was tapped. There, nothing is lost. A later tap
   * decides anew.
   */
  function whenLost(find: () => HTMLElement | null | undefined) {
    const inside = section.current?.contains(document.activeElement) === true;
    focusNext.current = inside ? find : undefined;
  }

  async function act(entry: Entry, action: EntryAction, quantity?: number) {
    const answer = await patch(entry, {
      status: STATUS[action],
      ...(quantity === undefined ? {} : { quantity }),
    });
    if (answer === undefined) return undefined;
    if (answer.ok) {
      whenLost(() => heading.current);
      setOpen((now) => (now?.entryId === entry.id ? undefined : now));
      say(happened(action, answer.data, quantity));
      void refresh();
      return undefined;
    }
    const { problem } = answer;
    const now = await refresh();
    const words = refusal(problem, entry, now);
    if (quantity !== undefined && problem.field === "quantity") return words;
    say({ failure: `${entry.name}: ${words}` });
    return undefined;
  }

  async function remove(entry: Entry) {
    if (removing.current.has(entry.id)) return;
    removing.current.add(entry.id);
    const answer = await removeEntry(household.id, entry.id);
    removing.current.delete(entry.id);
    if (answer.ok) {
      whenLost(() => field.current);
      await showEntries(queryClient, household.id, (list) =>
        list.filter(({ id }) => id !== entry.id),
      );
      say({ done: `Removed ${entry.name}.` });
    } else {
      say({ failure: `${entry.name}: ${problemMessage(answer.problem)}` });
    }
    void refresh();
  }

  /** One after the other: each is a change of its own that can be undone. */
  async function everythingArrived() {
    if (arriving.current) return;
    arriving.current = true;
    const missing: Entry[] = [];
    let unreachable: string | undefined;
    for (const entry of onItsWay) {
      const { quantity } = entry;
      if (entry.suggestedQuantity !== undefined && quantity === undefined) {
        // Nobody said how many, and a guess would make the amount wrong.
        missing.push(entry);
        continue;
      }
      const answer = await patch(entry, {
        status: "DONE",
        ...(quantity === undefined ? {} : { quantity }),
      });
      if (answer?.ok === true) continue;
      if (answer?.problem.status === 0) {
        unreachable = problemMessage(answer.problem);
        break;
      }
      missing.push(entry);
    }
    whenLost(() => heading.current);
    const now = await refresh();
    arriving.current = false;
    if (unreachable !== undefined) {
      say({ failure: unreachable });
      return;
    }
    const namesOf = (status: Entry["status"]) =>
      missing
        .filter(({ id }) => now?.find((one) => one.id === id)?.status === status)
        .map(({ name }) => name)
        .join(", ");
    const still = namesOf("ORDERED");
    const putBack = namesOf("TO_BUY");
    // What is gone from the list, somebody else was faster with.
    const failure = [
      ...(still === "" ? [] : [`Still on its way: ${still}.`]),
      ...(putBack === "" ? [] : [`Put back by someone, so not counted: ${putBack}.`]),
    ].join(" ");
    say(failure === "" ? { done: "Everything arrived." } : { failure });
  }

  function row(entry: Entry) {
    const isOpen = open?.entryId === entry.id && open.status === entry.status;
    return (
      <EntryRow
        key={entry.id}
        householdId={household.id}
        entry={entry}
        mayChange={mayChange}
        open={isOpen ? open.action : undefined}
        onOpen={(action) => {
          setOpen({ entryId: entry.id, status: entry.status, action });
          // If the entry goes away, the field goes with it.
          focusNext.current = () => heading.current;
        }}
        onCancel={(action) => {
          focusNext.current = () =>
            section.current?.querySelector<HTMLElement>(`[data-opens="${action}-${entry.id}"]`);
          setOpen(undefined);
        }}
        onAct={(action, quantity) => act(entry, action, quantity)}
        onRemove={() => void remove(entry)}
      />
    );
  }

  return (
    <section ref={section} className="card">
      <h2 ref={heading} tabIndex={-1}>
        To buy
      </h2>
      {entries.data === undefined && entries.error === null && <p>Loading…</p>}
      {entries.error !== null && <p role="alert">{failureMessage(entries.error)}</p>}
      {entries.data !== undefined && (
        <>
          {mayChangeItems(household.role) && (
            <AddEntry
              householdId={household.id}
              entries={all}
              field={field}
              onAdded={(name) => {
                say({ done: `Added ${name}.` });
              }}
            />
          )}
          {toBuy.length === 0 && <p>Nothing to buy.</p>}
          {toBuy.length > 0 && (
            <ul className="list" aria-label="To buy">
              {toBuy.map(row)}
            </ul>
          )}
          {onItsWay.length > 0 && (
            <>
              <div className="row">
                <h2>On its way</h2>
                {mayChange && (
                  <button type="button" onClick={() => void everythingArrived()}>
                    Everything arrived
                  </button>
                )}
              </div>
              <ul className="list" aria-label="On its way">
                {onItsWay.map(row)}
              </ul>
            </>
          )}
        </>
      )}
      <Notice notice={notice} onUndo={undo} />
    </section>
  );
}

function happened(action: EntryAction, entry: Entry, quantity?: number): TapNotice {
  const { name, amount, changeId, itemId } = entry;
  const what = quantity === undefined ? name : `${String(quantity)} ${name}`;
  // Counting may have stopped since the page was loaded.
  const came = amount === undefined ? name : what;
  const left = amount === undefined ? "" : `, ${String(amount)} left`;
  const undo =
    changeId === undefined || itemId === undefined
      ? {}
      : { undo: { id: changeId, itemId, itemName: name } };
  switch (action) {
    case "Ordered":
      return { done: `Ordered ${what}.` };
    case "Put back":
      return { done: `${name} is to buy again.` };
    case "Bought":
      return { done: `Bought ${came}${left}.`, ...undo };
    case "Arrived":
      return { done: `${came} arrived${left}.`, ...undo };
  }
}
