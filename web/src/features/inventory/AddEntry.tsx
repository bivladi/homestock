import { useQuery, useQueryClient } from "@tanstack/react-query";
import { type RefObject, type SyntheticEvent, useId, useRef, useState } from "react";

import { byName } from "../../shared/byName";
import type { Problem } from "../../shared/client";
import { problemMessage } from "../../shared/problems";
import { failureMessage, unwrap } from "../../shared/queries";
import { comparable } from "./comparable";
import { type Entry, type Item, listItems, loaded, type NewEntry } from "./inventoryCalls";
import { useNewEntry } from "./useEntries";

const MAX_OFFERED = 5;

/**
 * The field for putting something on the list. The name of an item adds that item, so that it gets
 * its amount when it comes home. Anything else is a text.
 */
export function AddEntry({
  householdId,
  entries,
  field,
  onAdded,
}: {
  householdId: string;
  entries: Entry[];
  field: RefObject<HTMLInputElement | null>;
  onAdded: (name: string) => void;
}) {
  const id = useId();
  const queryClient = useQueryClient();
  const query = {
    queryKey: loaded.items(householdId),
    queryFn: async () => unwrap(await listItems(householdId)),
  };
  const items = useQuery(query);
  const add = useNewEntry(householdId);
  const [text, setText] = useState("");
  const [error, setError] = useState<string>();
  const sending = useRef(false);
  const form = useRef<HTMLFormElement>(null);

  const wanted = comparable(text);
  const offered =
    wanted === "" || items.data === undefined
      ? []
      : byName<Item>(items.data.filter(({ name }) => comparable(name).includes(wanted))).slice(
          0,
          MAX_OFFERED,
        );

  /** Someone who went on to something else before the answer came stays there. */
  function backToField() {
    const now = document.activeElement;
    if (now === document.body || form.current?.contains(now) === true) field.current?.focus();
  }

  async function send(entry: NewEntry, name: string) {
    const answer = await add(entry);
    if (!answer.ok) {
      refuse(words(answer.problem));
      return;
    }
    setError(undefined);
    // What the person typed meanwhile stays.
    setText((now) => (now === text ? "" : now));
    onAdded(name);
    backToField();
  }

  function refuse(message: string) {
    setError(message);
    backToField();
  }

  async function addItem(item: Item) {
    if (entries.some(({ itemId }) => itemId === item.id)) {
      refuse(`${item.name} is already on the list.`);
      return;
    }
    await send({ itemId: item.id }, item.name);
  }

  async function submit() {
    if (wanted === "") {
      refuse("Enter what to buy.");
      return;
    }
    let known: Item[];
    try {
      // Without the items, the name of one would be taken for a text.
      known = items.data ?? (await queryClient.query(query));
    } catch (failure) {
      refuse(failureMessage(failure as Error));
      return;
    }
    const item = known.find(({ name }) => comparable(name) === wanted);
    await (item === undefined ? send({ text: text.trim() }, text.trim()) : addItem(item));
  }

  /** One at a time: a second tap before the answer is about the same thing. */
  async function once(action: () => Promise<void>) {
    if (sending.current) return;
    sending.current = true;
    try {
      await action();
    } finally {
      sending.current = false;
    }
  }

  return (
    <form
      ref={form}
      className="form"
      noValidate
      onSubmit={(event: SyntheticEvent) => {
        event.preventDefault();
        void once(submit);
      }}
    >
      <label htmlFor={`${id}-text`}>Add to the list</label>
      <div className="rename">
        <input
          ref={field}
          id={`${id}-text`}
          value={text}
          autoComplete="off"
          aria-invalid={error !== undefined}
          aria-describedby={error === undefined ? undefined : `${id}-error`}
          onChange={(event) => {
            setText(event.target.value);
            setError(undefined);
          }}
        />
        <button type="submit">Add</button>
      </div>
      {error !== undefined && (
        <p className="field-error" id={`${id}-error`}>
          {error}
        </p>
      )}
      {offered.length > 0 && (
        <ul className="offers" aria-label="Items with this name">
          {offered.map((item) => (
            <li key={item.id}>
              <button
                type="button"
                onClick={() => {
                  void once(() => addItem(item));
                }}
              >
                {item.name}
              </button>
            </li>
          ))}
        </ul>
      )}
    </form>
  );
}

function words(problem: Problem): string {
  return problem.code === "invalid-entry" && problem.detail !== undefined
    ? problem.detail
    : problemMessage(problem);
}
