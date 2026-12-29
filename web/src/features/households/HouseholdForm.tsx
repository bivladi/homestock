import { type SyntheticEvent, useId, useRef, useState } from "react";

import type { Problem } from "../../shared/client";
import { problemMessage } from "../../shared/problems";
import { useRefocus } from "../../shared/useRefocus";

export type Details = { name: string; timezone: string; currency: string };
type Field = keyof Details;

export const browserTimezone = Intl.DateTimeFormat().resolvedOptions().timeZone;

/** The browser's list, plus the current value in case the list leaves it out (UTC, for one). */
function choices(kind: "timeZone" | "currency", current: string): string[] {
  const values = Intl.supportedValuesOf(kind);
  return values.includes(current) ? values : [current, ...values].sort();
}

// The server's rule: characters as people see them, so an emoji made of several counts as one.
const MAX_NAME_LENGTH = 80;
const characters = new Intl.Segmenter(undefined, { granularity: "grapheme" });

function visibleLength(text: string): number {
  return [...characters.segment(text)].length;
}

/**
 * Name, timezone and currency, for a new household and for its settings. onSubmit answers with
 * the server's Problem, or nothing when it worked.
 */
export function HouseholdForm({
  heading,
  initial,
  submitLabel,
  onSubmit,
}: {
  heading: string;
  initial: Details;
  submitLabel: string;
  onSubmit: (details: Details) => Promise<Problem | undefined>;
}) {
  const id = useId();
  const [details, setDetails] = useState(initial);
  const [errors, setErrors] = useState<Partial<Record<Field, string>>>({});
  const [failure, setFailure] = useState<string>();
  const [sending, setSending] = useState(false);
  const form = useRef<HTMLFormElement>(null);
  const focus = useRefocus(form);

  async function submit(event: SyntheticEvent) {
    event.preventDefault();
    focus.submitted();
    setErrors({});
    setFailure(undefined);
    const name = details.name.trim();
    if (name === "") {
      setErrors({ name: "Enter a name." });
      focus.refused();
      return;
    }
    if (visibleLength(name) > MAX_NAME_LENGTH) {
      setErrors({ name: "The name must have 1 to 80 characters." });
      focus.refused();
      return;
    }
    setSending(true);
    const problem = await onSubmit({ ...details, name });
    setSending(false);
    if (problem === undefined) {
      return;
    }
    focus.refused();
    const field = problem.field;
    if (field === "name" || field === "timezone" || field === "currency") {
      setErrors({ [field]: problem.detail ?? "Check this field." });
    } else {
      setFailure(problemMessage(problem));
    }
  }

  function change(field: Field, value: string) {
    setDetails({ ...details, [field]: value });
  }

  function fieldProps(field: Field) {
    return {
      id: `${id}-${field}`,
      value: details[field],
      "aria-invalid": errors[field] !== undefined,
      "aria-describedby": errors[field] === undefined ? undefined : `${id}-${field}-error`,
    };
  }

  function message(field: Field) {
    const text = errors[field];
    return text === undefined ? null : (
      <p className="field-error" id={`${id}-${field}-error`}>
        {text}
      </p>
    );
  }

  return (
    <form ref={form} className="card" onSubmit={(event) => void submit(event)} noValidate>
      <h2>{heading}</h2>
      <label htmlFor={`${id}-name`}>Name</label>
      <input
        {...fieldProps("name")}
        autoComplete="off"
        onChange={(event) => {
          change("name", event.target.value);
        }}
      />
      {message("name")}
      <label htmlFor={`${id}-timezone`}>Timezone</label>
      <select
        {...fieldProps("timezone")}
        onChange={(event) => {
          change("timezone", event.target.value);
        }}
      >
        {choices("timeZone", initial.timezone).map((zone) => (
          <option key={zone}>{zone}</option>
        ))}
      </select>
      {message("timezone")}
      <label htmlFor={`${id}-currency`}>Currency</label>
      <select
        {...fieldProps("currency")}
        onChange={(event) => {
          change("currency", event.target.value);
        }}
      >
        {choices("currency", initial.currency).map((code) => (
          <option key={code}>{code}</option>
        ))}
      </select>
      {message("currency")}
      {failure !== undefined && <p role="alert">{failure}</p>}
      <button type="submit" disabled={sending}>
        {submitLabel}
      </button>
    </form>
  );
}
