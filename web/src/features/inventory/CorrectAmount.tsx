import { type SyntheticEvent, useEffect, useId, useRef, useState } from "react";

import { problemMessage } from "../../shared/problems";
import { useRefocus } from "../../shared/useRefocus";
import type { Item } from "./inventoryCalls";
import { useItemPatch } from "./useItemPatch";
import { NOT_A_WHOLE_NUMBER, wholeNumber } from "./wholeNumber";

/** Says how many there really are, or stops counting. */
export function CorrectAmount({
  householdId,
  item,
  onClose,
}: {
  householdId: string;
  item: Item;
  onClose: () => void;
}) {
  const id = useId();
  const patch = useItemPatch(householdId, item);
  const [amount, setAmount] = useState(item.amount === undefined ? "" : String(item.amount));
  const [counted, setCounted] = useState(item.amount !== undefined);
  const [error, setError] = useState<string>();
  const [failure, setFailure] = useState<string>();
  const [sending, setSending] = useState(false);
  const form = useRef<HTMLFormElement>(null);
  const focus = useRefocus(form);

  useEffect(() => {
    form.current?.querySelector("input")?.focus();
  }, []);

  async function submit(event: SyntheticEvent) {
    event.preventDefault();
    if (sending) return;
    focus.submitted();
    setFailure(undefined);
    const wanted = wholeNumber(amount);
    if (counted && wanted === undefined) {
      setError(NOT_A_WHOLE_NUMBER);
      focus.refused();
      return;
    }
    setError(undefined);
    setSending(true);
    // Sent even if it looks the same: the amount on the page may be old.
    const problem = await patch(
      counted && wanted !== undefined ? { amount: wanted } : { counted: false },
    );
    setSending(false);
    if (problem === undefined) {
      onClose();
      return;
    }
    if (problem.field === "amount") setError(problem.detail ?? NOT_A_WHOLE_NUMBER);
    else setFailure(problemMessage(problem));
    focus.refused();
  }

  return (
    <form ref={form} className="form" onSubmit={(event) => void submit(event)} noValidate>
      {counted && (
        <>
          <label htmlFor={`${id}-amount`}>Amount</label>
          <input
            id={`${id}-amount`}
            value={amount}
            autoComplete="off"
            inputMode="numeric"
            aria-invalid={error !== undefined}
            aria-describedby={error === undefined ? undefined : `${id}-error`}
            onChange={(event) => {
              setAmount(event.target.value);
            }}
          />
          {error !== undefined && (
            <p className="field-error" id={`${id}-error`}>
              {error}
            </p>
          )}
        </>
      )}
      <label className="choice">
        <input
          type="checkbox"
          checked={counted}
          onChange={(event) => {
            setCounted(event.target.checked);
          }}
        />
        Count this item
      </label>
      {failure !== undefined && <p role="alert">{failure}</p>}
      <div className="actions">
        <button type="submit" disabled={sending}>
          Save
        </button>
        <button type="button" className="quiet" onClick={onClose}>
          Cancel
        </button>
      </div>
    </form>
  );
}
