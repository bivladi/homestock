import { useQueryClient } from "@tanstack/react-query";
import { type SyntheticEvent, useEffect, useId, useRef, useState } from "react";
import { Link } from "react-router";

import { Confirm } from "../../shared/Confirm";
import { mayChangeItems } from "../../shared/permissions";
import { problemMessage } from "../../shared/problems";
import { failureMessage } from "../../shared/queries";
import { useRefocus } from "../../shared/useRefocus";
import { type Household, loaded, type Place, removePlace, renamePlace } from "./inventoryCalls";
import { placeProblem, useNewPlace, usePlaces } from "./usePlaces";

type Open = { kind: "rename" | "remove"; placeId: string } | undefined;

/** The places of a household: to see them, and to add, rename and remove them where allowed. */
export function Places({ household }: { household: Household }) {
  const queryClient = useQueryClient();
  const places = usePlaces(household.id);
  const [open, setOpen] = useState<Open>();
  const [removing, setRemoving] = useState<string>();
  const [failure, setFailure] = useState<string>();
  const heading = useRef<HTMLHeadingElement>(null);
  const list = useRef<HTMLUListElement>(null);
  // Finds what gets the focus after the next render, when its button is back.
  const focusNext = useRef<() => HTMLElement | null | undefined>(undefined);
  const mayChange = mayChangeItems(household.role);

  useEffect(() => {
    const next = focusNext.current;
    focusNext.current = undefined;
    // Only when the focus was lost: the person may have moved on meanwhile.
    if (next !== undefined && document.activeElement === document.body) {
      (next() ?? heading.current)?.focus();
    }
  }, [open, removing]);

  /** Closes the field or question, and gives the focus back to the button that opened it. */
  function close(kind: "rename" | "remove", placeId: string) {
    focusNext.current = () =>
      list.current?.querySelector<HTMLElement>(`[data-opens="${kind}-${placeId}"]`);
    setOpen(undefined);
  }

  function loadAgain() {
    return queryClient.invalidateQueries({ queryKey: loaded.places(household.id) });
  }

  async function remove(place: Place) {
    setOpen(undefined);
    setFailure(undefined);
    setRemoving(place.id);
    const answer = await removePlace(household.id, place.id);
    if (!answer.ok) setFailure(problemMessage(answer.problem));
    // Also after a refusal: somebody else may have removed it first.
    await loadAgain();
    focusNext.current = () =>
      list.current?.querySelector<HTMLElement>(`[data-opens="remove-${place.id}"]`);
    setRemoving(undefined);
  }

  return (
    <>
      <Link to={`/households/${household.id}/items`} className="back">
        Items
      </Link>
      <section className="card">
        <h2 ref={heading} tabIndex={-1}>
          Places
        </h2>
        {places.data === undefined && places.error === null && <p>Loading…</p>}
        {places.error !== null && <p role="alert">{failureMessage(places.error)}</p>}
        {places.data?.length === 0 && <p>No places yet.</p>}
        <ul className="member-list" ref={list}>
          {places.data?.map((place) => (
            <li key={place.id} aria-label={place.name}>
              {open?.kind === "rename" && open.placeId === place.id ? (
                <RenamePlace
                  householdId={household.id}
                  place={place}
                  onClose={() => {
                    close("rename", place.id);
                  }}
                  onRenamed={loadAgain}
                />
              ) : (
                <>
                  <span className="place-name">{place.name}</span>
                  <span className="role">{itemCount(place)}</span>
                  {mayChange && (
                    <>
                      <button
                        type="button"
                        className="quiet"
                        data-opens={`rename-${place.id}`}
                        aria-label={`Rename ${place.name}`}
                        disabled={removing === place.id}
                        onClick={() => {
                          setFailure(undefined);
                          setOpen({ kind: "rename", placeId: place.id });
                        }}
                      >
                        Rename
                      </button>
                      <button
                        type="button"
                        className="quiet"
                        data-opens={`remove-${place.id}`}
                        aria-label={`Remove ${place.name}`}
                        disabled={removing === place.id}
                        onClick={() => {
                          setFailure(undefined);
                          setOpen({ kind: "remove", placeId: place.id });
                        }}
                      >
                        Remove
                      </button>
                    </>
                  )}
                </>
              )}
              {open?.kind === "remove" && open.placeId === place.id && (
                <Confirm
                  question={removeQuestion(place)}
                  yes="Remove"
                  onYes={() => void remove(place)}
                  onNo={() => {
                    close("remove", place.id);
                  }}
                />
              )}
            </li>
          ))}
        </ul>
        {failure !== undefined && <p role="alert">{failure}</p>}
        {mayChange && <AddPlace householdId={household.id} />}
      </section>
    </>
  );
}

function itemCount({ itemCount: count }: Place): string {
  return count === 1 ? "1 item" : `${String(count)} items`;
}

function removeQuestion(place: Place): string {
  const question = `Remove ${place.name}?`;
  if (place.itemCount === 0) return question;
  return `${question} ${itemCount(place)} ${place.itemCount === 1 ? "loses" : "lose"} this label.`;
}

function AddPlace({ householdId }: { householdId: string }) {
  const id = useId();
  const newPlace = useNewPlace(householdId);
  const form = useRef<HTMLFormElement>(null);
  const focus = useRefocus(form);

  async function submit(event: SyntheticEvent) {
    event.preventDefault();
    focus.submitted();
    if ((await newPlace.add()) === undefined) focus.refused();
  }

  return (
    <form ref={form} className="form" onSubmit={(event) => void submit(event)} noValidate>
      <label htmlFor={id}>New place</label>
      <div className="row">
        <input
          id={id}
          value={newPlace.name}
          autoComplete="off"
          aria-invalid={newPlace.error !== undefined}
          aria-describedby={newPlace.error === undefined ? undefined : `${id}-error`}
          onChange={(event) => {
            newPlace.setName(event.target.value);
          }}
        />
        <button type="submit">Add place</button>
      </div>
      {newPlace.error !== undefined && (
        <p className="field-error" id={`${id}-error`}>
          {newPlace.error}
        </p>
      )}
    </form>
  );
}

function RenamePlace({
  householdId,
  place,
  onClose,
  onRenamed,
}: {
  householdId: string;
  place: Place;
  onClose: () => void;
  onRenamed: () => Promise<void>;
}) {
  const id = useId();
  // What the person saw when they started, with its version.
  const [seen] = useState(place);
  const [name, setName] = useState(place.name);
  const [error, setError] = useState<string>();
  const [sending, setSending] = useState(false);
  const field = useRef<HTMLInputElement>(null);

  const form = useRef<HTMLFormElement>(null);
  const focus = useRefocus(form);
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    field.current?.focus();
    return () => {
      mounted.current = false;
    };
  }, []);

  async function submit(event: SyntheticEvent) {
    event.preventDefault();
    if (sending) return;
    setError(undefined);
    focus.submitted();
    if (name.trim() === "") {
      setError("Enter a name.");
      focus.refused();
      return;
    }
    setSending(true);
    const answer = await renamePlace(householdId, seen, name.trim());
    if (answer.ok) {
      await onRenamed();
      // Closed already when the person went on to another place, which must stay open.
      if (mounted.current) onClose();
    } else {
      setError(placeProblem(answer.problem));
      setSending(false);
      focus.refused();
    }
  }

  return (
    <form ref={form} className="rename" onSubmit={(event) => void submit(event)} noValidate>
      <input
        ref={field}
        aria-label={`New name of ${seen.name}`}
        value={name}
        autoComplete="off"
        aria-invalid={error !== undefined}
        aria-describedby={error === undefined ? undefined : `${id}-error`}
        onChange={(event) => {
          setName(event.target.value);
        }}
      />
      <button type="submit" disabled={sending}>
        Save
      </button>
      <button type="button" className="quiet" onClick={onClose}>
        Cancel
      </button>
      {error !== undefined && (
        <p className="field-error" id={`${id}-error`}>
          {error}
        </p>
      )}
    </form>
  );
}
