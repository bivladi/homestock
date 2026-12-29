import { useEffect, useState } from "react";
import { Link } from "react-router";

import { byName } from "../../shared/byName";
import { CreateHousehold } from "./CreateHousehold";
import { type HouseholdSummary, listHouseholds } from "./householdCalls";

type State =
  { kind: "loading" } | { kind: "failed" } | { kind: "loaded"; households: HouseholdSummary[] };

export function Home() {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [creating, setCreating] = useState(false);

  useEffect(() => {
    void listHouseholds().then((answer) => {
      setState(
        answer.ok ? { kind: "loaded", households: byName(answer.data) } : { kind: "failed" },
      );
    });
  }, []);

  if (state.kind === "loading") {
    return <p>Loading…</p>;
  }
  if (state.kind === "failed") {
    return <p role="alert">Something went wrong. Try again later.</p>;
  }
  if (state.households.length === 0) {
    return <CreateHousehold heading="Create your first household" />;
  }
  return (
    <>
      <section className="card">
        <div className="row">
          <h2>Your households</h2>
          {!creating && (
            <button
              type="button"
              onClick={() => {
                setCreating(true);
              }}
            >
              New
            </button>
          )}
        </div>
        <ul className="list">
          {state.households.map((household) => (
            <li key={household.id} className="row">
              <Link to={`/households/${household.id}`}>{household.name}</Link>
              <span className="role">{household.role}</span>
            </li>
          ))}
        </ul>
      </section>
      {creating && <CreateHousehold />}
    </>
  );
}
