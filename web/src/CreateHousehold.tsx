import { type SyntheticEvent, useId, useState } from "react";
import { useNavigate } from "react-router";

import { createHousehold } from "./households";

const browserTimezone = Intl.DateTimeFormat().resolvedOptions().timeZone;

/** The browser's list, plus its own timezone in case the list leaves it out (UTC, for one). */
function choices(kind: "timeZone" | "currency", preset: string): string[] {
  const values = Intl.supportedValuesOf(kind);
  return values.includes(preset) ? values : [preset, ...values].sort();
}

const timezones = choices("timeZone", browserTimezone);
const currencies = choices("currency", "EUR");

type Field = "name" | "timezone" | "currency";

export function CreateHousehold({ heading = "New household" }: { heading?: string }) {
  const navigate = useNavigate();
  const id = useId();
  const [name, setName] = useState("");
  const [timezone, setTimezone] = useState(browserTimezone);
  const [currency, setCurrency] = useState("EUR");
  const [errors, setErrors] = useState<Partial<Record<Field, string>>>({});
  const [failed, setFailed] = useState(false);
  const [sending, setSending] = useState(false);

  async function submit(event: SyntheticEvent) {
    event.preventDefault();
    if (name.trim() === "") {
      setErrors({ name: "Enter a name." });
      return;
    }
    setSending(true);
    const answer = await createHousehold({ name: name.trim(), timezone, currency });
    setSending(false);
    if (answer.ok) {
      void navigate(`/households/${answer.data.id}`);
      return;
    }
    const field = answer.problem.field;
    if (field === "name" || field === "timezone" || field === "currency") {
      setErrors({ [field]: answer.problem.detail ?? "Check this field." });
    } else {
      setFailed(true);
    }
  }

  function describedBy(field: Field) {
    return errors[field] === undefined ? undefined : `${id}-${field}-error`;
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
    <form className="card" onSubmit={(event) => void submit(event)} noValidate>
      <h2>{heading}</h2>
      <label htmlFor={`${id}-name`}>Name</label>
      <input
        id={`${id}-name`}
        value={name}
        maxLength={80}
        autoComplete="off"
        aria-invalid={errors.name !== undefined}
        aria-describedby={describedBy("name")}
        onChange={(event) => {
          setName(event.target.value);
        }}
      />
      {message("name")}
      <label htmlFor={`${id}-timezone`}>Timezone</label>
      <select
        id={`${id}-timezone`}
        value={timezone}
        aria-invalid={errors.timezone !== undefined}
        aria-describedby={describedBy("timezone")}
        onChange={(event) => {
          setTimezone(event.target.value);
        }}
      >
        {timezones.map((zone) => (
          <option key={zone}>{zone}</option>
        ))}
      </select>
      {message("timezone")}
      <label htmlFor={`${id}-currency`}>Currency</label>
      <select
        id={`${id}-currency`}
        value={currency}
        aria-invalid={errors.currency !== undefined}
        aria-describedby={describedBy("currency")}
        onChange={(event) => {
          setCurrency(event.target.value);
        }}
      >
        {currencies.map((code) => (
          <option key={code}>{code}</option>
        ))}
      </select>
      {message("currency")}
      {failed && <p role="alert">Something went wrong. Try again later.</p>}
      <button type="submit" disabled={sending}>
        Create
      </button>
    </form>
  );
}
