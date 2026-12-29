import { useQueryClient } from "@tanstack/react-query";
import { type SyntheticEvent, useId, useRef, useState } from "react";

import type { Problem } from "../../shared/client";
import { problemMessage } from "../../shared/problems";
import { failureMessage } from "../../shared/queries";
import { useRefocus } from "../../shared/useRefocus";
import { loaded } from "./inventoryCalls";
import { useNewPlace, usePlaces } from "./usePlaces";

export type ItemValues = {
  name: string;
  /** Missing when the item is not counted. */
  amount?: number;
  unit: string;
  minimum: number;
  placeIds: string[];
};
type TextField = "name" | "amount" | "unit" | "minimum";
type Field = TextField | "placeIds";

function isField(field: string | undefined): field is Field {
  return ["name", "amount", "unit", "minimum", "placeIds"].includes(field ?? "");
}

/** Only digits: "2,5" and "1e3" are not whole numbers a person would mean. */
function wholeNumber(text: string): number | undefined {
  return /^\d{1,4}$/.test(text.trim()) ? Number(text.trim()) : undefined;
}

/**
 * For a new item and for changing one. onSubmit answers with the server's Problem, or nothing when
 * it worked. Later changes of initial do not touch what the person sees.
 */
export function ItemForm({
  householdId,
  initial,
  withAmount,
  submitLabel,
  onSubmit,
}: {
  householdId: string;
  initial: Omit<ItemValues, "amount">;
  withAmount: boolean;
  submitLabel: string;
  onSubmit: (values: ItemValues) => Promise<Problem | undefined>;
}) {
  const id = useId();
  const queryClient = useQueryClient();
  const places = usePlaces(householdId);
  const newPlace = useNewPlace(householdId);
  const [texts, setTexts] = useState({
    name: initial.name,
    amount: "",
    unit: initial.unit,
    minimum: String(initial.minimum),
  });
  const [counted, setCounted] = useState(true);
  const [chosen, setChosen] = useState(initial.placeIds);
  // The same as chosen, but up to date while the form waits for an answer.
  const chosenNow = useRef(initial.placeIds);
  const [errors, setErrors] = useState<Partial<Record<Field, string>>>({});
  const [failure, setFailure] = useState<string>();
  const [sending, setSending] = useState(false);
  const form = useRef<HTMLFormElement>(null);
  const focus = useRefocus(form);

  function choose(placeId: string, wanted: boolean) {
    const others = chosenNow.current.filter((one) => one !== placeId);
    chosenNow.current = wanted ? [...others, placeId] : others;
    setChosen(chosenNow.current);
  }

  /**
   * A place that somebody removed meanwhile has no checkbox anymore, so it must not be sent. A list
   * from before this form opened proves nothing: it may not know a place that is new.
   */
  function withoutRemoved(placeIds: string[]): string[] {
    const { data, error, isFetchedAfterMount } = places;
    // A failed request counts as fetched too, and leaves the old list.
    if (data === undefined || error !== null || !isFetchedAfterMount) return placeIds;
    return placeIds.filter((placeId) => data.some((place) => place.id === placeId));
  }

  async function submit(event: SyntheticEvent) {
    event.preventDefault();
    if (sending) return;
    focus.submitted();
    setFailure(undefined);
    const amount = wholeNumber(texts.amount);
    const minimum = wholeNumber(texts.minimum);
    const askAmount = withAmount && counted;
    const wrong: typeof errors = {};
    if (texts.name.trim() === "") wrong.name = "Enter a name.";
    if (askAmount && amount === undefined) wrong.amount = "Enter a whole number from 0 to 9999.";
    if (minimum === undefined) wrong.minimum = "Enter a whole number from 0 to 9999.";
    setErrors(wrong);
    if (minimum === undefined || Object.keys(wrong).length > 0) {
      focus.refused();
      return;
    }

    setSending(true);
    let added: string[] = [];
    if (newPlace.name.trim() !== "") {
      // Typed but not added yet: the person expects it to be saved with the item.
      const place = await newPlace.add();
      if (place === undefined) {
        setSending(false);
        focus.refused();
        return;
      }
      choose(place.id, true);
      added = [place.id];
    }
    // The list may not have the added place yet.
    const known = withoutRemoved(chosenNow.current).filter((one) => !added.includes(one));
    const problem = await onSubmit({
      name: texts.name.trim(),
      ...(askAmount && amount !== undefined ? { amount } : {}),
      unit: texts.unit.trim(),
      minimum,
      placeIds: [...known, ...added],
    });
    setSending(false);
    if (problem === undefined) return;
    focus.refused();
    if (problem.field === "placeIds") {
      setErrors({ placeIds: "One of the places no longer exists." });
      void queryClient.invalidateQueries({ queryKey: loaded.places(householdId) });
    } else if (isField(problem.field)) {
      setErrors({ [problem.field]: problem.detail ?? "Check this field." });
    } else {
      setFailure(problemMessage(problem));
    }
  }

  async function addNewPlace() {
    const place = await newPlace.add();
    if (place !== undefined) choose(place.id, true);
  }

  function textField(field: TextField, label: string, numeric = false) {
    const error = errors[field];
    return (
      <>
        <label htmlFor={`${id}-${field}`}>{label}</label>
        <input
          id={`${id}-${field}`}
          value={texts[field]}
          autoComplete="off"
          inputMode={numeric ? "numeric" : undefined}
          aria-invalid={error !== undefined}
          aria-describedby={error === undefined ? undefined : `${id}-${field}-error`}
          onChange={(event) => {
            setTexts({ ...texts, [field]: event.target.value });
          }}
        />
        {error !== undefined && (
          <p className="field-error" id={`${id}-${field}-error`}>
            {error}
          </p>
        )}
      </>
    );
  }

  return (
    <form ref={form} className="card" onSubmit={(event) => void submit(event)} noValidate>
      {textField("name", "Name")}
      {withAmount && (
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
      )}
      {withAmount && counted && textField("amount", "Amount", true)}
      {textField("unit", "Unit, such as rolls")}
      {textField("minimum", "Minimum", true)}
      <fieldset>
        <legend>Places</legend>
        {places.data?.map((place) => (
          <label className="choice" key={place.id}>
            <input
              type="checkbox"
              checked={chosen.includes(place.id)}
              onChange={(event) => {
                choose(place.id, event.target.checked);
              }}
            />
            {place.name}
          </label>
        ))}
        {places.data === undefined && places.error !== null && (
          <p role="alert">{failureMessage(places.error)}</p>
        )}
        {errors.placeIds !== undefined && <p role="alert">{errors.placeIds}</p>}
        <label htmlFor={`${id}-new-place`}>New place</label>
        <div className="row">
          <input
            id={`${id}-new-place`}
            value={newPlace.name}
            autoComplete="off"
            aria-invalid={newPlace.error !== undefined}
            aria-describedby={newPlace.error === undefined ? undefined : `${id}-new-place-error`}
            onChange={(event) => {
              newPlace.setName(event.target.value);
            }}
            onKeyDown={(event) => {
              if (event.key !== "Enter") return;
              // Otherwise the browser would send the whole form.
              event.preventDefault();
              void addNewPlace();
            }}
          />
          <button type="button" disabled={sending} onClick={() => void addNewPlace()}>
            Add place
          </button>
        </div>
        {newPlace.error !== undefined && (
          <p className="field-error" id={`${id}-new-place-error`}>
            {newPlace.error}
          </p>
        )}
      </fieldset>
      {failure !== undefined && <p role="alert">{failure}</p>}
      <button type="submit" disabled={sending}>
        {submitLabel}
      </button>
    </form>
  );
}
