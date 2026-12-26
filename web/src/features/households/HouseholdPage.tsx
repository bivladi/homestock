import { useEffect, useRef, useState } from "react";
import { Link, useParams } from "react-router";

import type { Me } from "../../shared/api";
import { HouseholdForm } from "./HouseholdForm";
import {
  getHousehold,
  type Household,
  type HouseholdChanges,
  updateHousehold,
} from "./householdCalls";
import { Invitations } from "../invitations/Invitations";
import { Members } from "../members/Members";
import { mayChangeDetails } from "../../shared/permissions";

type Loaded =
  | { kind: "notFound" }
  | { kind: "failed" }
  | { kind: "loaded"; household: Household; saved: boolean };

// Each answer remembers the id it is for, so another id shows "Loading…", not the old household.
type State = { kind: "loading" } | Loaded;

export function HouseholdPage({ me }: { me: Me }) {
  const { id = "" } = useParams();
  const [answered, setAnswered] = useState<Loaded & { for: string }>();
  const state: State = answered?.for === id ? answered : { kind: "loading" };

  // The household on the page now. A late answer for another one is dropped.
  const shownId = useRef(id);

  function show(loaded: Loaded, forId: string) {
    if (shownId.current === forId) setAnswered({ ...loaded, for: forId });
  }

  useEffect(() => {
    let current = true;
    shownId.current = id;
    void getHousehold(id).then((answer) => {
      // An answer for a household the page has left is dropped.
      if (!current) return;
      if (answer.ok) {
        setAnswered({ kind: "loaded", household: answer.data, saved: false, for: id });
      } else {
        setAnswered({ kind: answer.problem.status === 404 ? "notFound" : "failed", for: id });
      }
    });
    return () => {
      current = false;
    };
  }, [id]);

  return (
    <>
      <Link to="/" className="back">
        Your households
      </Link>
      {state.kind === "loading" && <p>Loading…</p>}
      {state.kind === "notFound" && (
        <p role="alert">This household does not exist, or you are not a member of it.</p>
      )}
      {state.kind === "failed" && <p role="alert">Something went wrong. Try again later.</p>}
      {state.kind === "loaded" && (
        <section className="card">
          <h2>{state.household.name}</h2>
          <p>Your role: {state.household.role}</p>
          <dl className="details">
            <dt>Timezone</dt>
            <dd>{state.household.timezone}</dd>
            <dt>Currency</dt>
            <dd>{state.household.currency}</dd>
          </dl>
          {state.saved && <p role="status">Saved.</p>}
        </section>
      )}
      {state.kind === "loaded" && mayChangeDetails(state.household.role) && (
        <HouseholdForm
          // A new version starts the form again from what the server holds.
          key={state.household.version}
          heading="Settings"
          initial={state.household}
          submitLabel="Save"
          onSubmit={async (details) => {
            const household = state.household;
            const changes: HouseholdChanges = { version: household.version };
            if (details.name !== household.name) changes.name = details.name;
            if (details.timezone !== household.timezone) changes.timezone = details.timezone;
            if (details.currency !== household.currency) changes.currency = details.currency;
            const answer = await updateHousehold(household.id, changes);
            if (!answer.ok) {
              show({ kind: "loaded", household, saved: false }, household.id);
              return answer.problem;
            }
            show({ kind: "loaded", household: answer.data, saved: true }, household.id);
            return undefined;
          }}
        />
      )}
      {state.kind === "loaded" && <Members household={state.household} me={me} />}
      {state.kind === "loaded" && <Invitations household={state.household} />}
    </>
  );
}
