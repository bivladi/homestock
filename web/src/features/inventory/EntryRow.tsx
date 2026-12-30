import { type SyntheticEvent, useEffect, useId, useRef, useState } from "react";
import { Link } from "react-router";

import { useRefocus } from "../../shared/useRefocus";
import { entryText } from "./entryText";
import type { Entry } from "./inventoryCalls";
import { wholeNumber } from "./wholeNumber";

/** What a person can do with an entry. The words are on the buttons. */
export type EntryAction = "Ordered" | "Bought" | "Arrived" | "Put back";

const ACTIONS: Record<Entry["status"], EntryAction[]> = {
  TO_BUY: ["Ordered", "Bought"],
  ORDERED: ["Arrived", "Put back"],
  DONE: [],
};

/** One line of the list, with its buttons or, for a counted item, the field "How many?". */
export function EntryRow({
  householdId,
  entry,
  mayChange,
  open,
  onOpen,
  onCancel,
  onAct,
  onRemove,
}: {
  householdId: string;
  entry: Entry;
  mayChange: boolean;
  /** The action whose field is open in this row. */
  open: EntryAction | undefined;
  onOpen: (action: EntryAction) => void;
  onCancel: (action: EntryAction) => void;
  /** Answers with what is wrong with the number, if that is the problem. */
  onAct: (action: EntryAction, quantity?: number) => Promise<string | undefined>;
  onRemove: () => void;
}) {
  const { id, itemId, name, suggestedQuantity } = entry;
  return (
    <li className="entry">
      <div className="row">
        {itemId === undefined ? (
          <span className="name">{name}</span>
        ) : (
          <Link className="name" to={`/households/${householdId}/items/${itemId}`}>
            {name}
          </Link>
        )}
        {mayChange && entry.removable && (
          <button type="button" className="quiet" aria-label={`Remove ${name}`} onClick={onRemove}>
            ×
          </button>
        )}
      </div>
      <span className="where">{entryText(entry)}</span>
      {mayChange && open === undefined && (
        <div className="actions">
          {ACTIONS[entry.status].map((action) => (
            <button
              key={action}
              type="button"
              className={action === "Put back" ? "quiet" : undefined}
              aria-label={`${action}: ${name}`}
              data-opens={`${action}-${id}`}
              onClick={() => {
                if (suggestedQuantity === undefined || action === "Put back") void onAct(action);
                else onOpen(action);
              }}
            >
              {action}
            </button>
          ))}
        </div>
      )}
      {mayChange && open !== undefined && (
        <HowMany
          key={open}
          action={open}
          suggested={suggestedQuantity ?? 1}
          onSend={(quantity) => onAct(open, quantity)}
          onCancel={() => {
            onCancel(open);
          }}
        />
      )}
    </li>
  );
}

const NOT_A_QUANTITY = "Enter a whole number from 1 to 9999.";

function HowMany({
  action,
  suggested,
  onSend,
  onCancel,
}: {
  action: EntryAction;
  /** Only where the field starts: what a person typed stays when the list loads again. */
  suggested: number;
  onSend: (quantity: number) => Promise<string | undefined>;
  onCancel: () => void;
}) {
  const id = useId();
  const [text, setText] = useState(String(suggested));
  const [error, setError] = useState<string>();
  const form = useRef<HTMLFormElement>(null);
  const field = useRef<HTMLInputElement>(null);
  const focus = useRefocus(form);

  useEffect(() => {
    field.current?.focus();
    field.current?.select();
  }, []);

  async function submit(event: SyntheticEvent) {
    event.preventDefault();
    focus.submitted();
    const quantity = wholeNumber(text);
    const problem =
      quantity === undefined || quantity === 0 ? NOT_A_QUANTITY : await onSend(quantity);
    setError(problem);
    if (problem !== undefined) focus.refused();
  }

  return (
    <form ref={form} className="form" noValidate onSubmit={(event) => void submit(event)}>
      <label htmlFor={`${id}-quantity`}>How many?</label>
      <input
        ref={field}
        id={`${id}-quantity`}
        value={text}
        autoComplete="off"
        inputMode="numeric"
        aria-invalid={error !== undefined}
        aria-describedby={error === undefined ? undefined : `${id}-error`}
        onChange={(event) => {
          setText(event.target.value);
        }}
      />
      {error !== undefined && (
        <p className="field-error" id={`${id}-error`}>
          {error}
        </p>
      )}
      <div className="actions">
        <button type="submit">{action}</button>
        <button type="button" className="quiet" onClick={onCancel}>
          Cancel
        </button>
      </div>
    </form>
  );
}
