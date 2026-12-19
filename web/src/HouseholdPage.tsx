import { useEffect, useState } from "react";
import { Link, useParams } from "react-router";

import { HouseholdForm } from "./HouseholdForm";
import {
  getHousehold,
  type Household,
  type HouseholdChanges,
  mayChangeDetails,
  updateHousehold,
} from "./households";

type State =
  | { kind: "loading" }
  | { kind: "notFound" }
  | { kind: "failed" }
  | { kind: "loaded"; household: Household };

export function HouseholdPage() {
  const { id = "" } = useParams();
  const [state, setState] = useState<State>({ kind: "loading" });
  const [saved, setSaved] = useState(false);

  useEffect(() => {
    void getHousehold(id).then((answer) => {
      if (answer.ok) {
        setState({ kind: "loaded", household: answer.data });
      } else {
        setState({ kind: answer.problem.status === 404 ? "notFound" : "failed" });
      }
    });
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
          {saved && <p role="status">Saved.</p>}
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
              setSaved(false);
              return answer.problem;
            }
            setState({ kind: "loaded", household: answer.data });
            setSaved(true);
            return undefined;
          }}
        />
      )}
    </>
  );
}
