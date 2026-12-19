import { useEffect, useState } from "react";
import { Link, useParams } from "react-router";

import { getHousehold, type Household } from "./households";

type State =
  | { kind: "loading" }
  | { kind: "notFound" }
  | { kind: "failed" }
  | { kind: "loaded"; household: Household };

export function HouseholdPage() {
  const { id = "" } = useParams();
  const [state, setState] = useState<State>({ kind: "loading" });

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
        </section>
      )}
    </>
  );
}
