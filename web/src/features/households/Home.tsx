import { useQuery } from "@tanstack/react-query";
import { useEffect, useRef, useState } from "react";
import { Link } from "react-router";

import { byName } from "../../shared/byName";
import { failureMessage, unwrap } from "../../shared/queries";
import { CreateHousehold } from "./CreateHousehold";
import { type HouseholdSummary, listHouseholds } from "./householdCalls";
import { useDeleted } from "./useDeleted";

export function Home() {
  const deleted = useDeleted();
  return (
    <>
      {deleted !== undefined && <Deleted name={deleted} />}
      <Households />
    </>
  );
}

function Deleted({ name }: { name: string }) {
  const message = useRef<HTMLParagraphElement>(null);

  // The button that was pressed is gone. The focus also makes a screen reader read this.
  useEffect(() => {
    message.current?.focus();
  }, []);

  return (
    <p ref={message} tabIndex={-1} role="status" className="wraps">
      {`${name} was deleted.`}
    </p>
  );
}

function Households() {
  const { data: households, error } = useQuery({
    queryKey: ["households"],
    queryFn: async () => unwrap(await listHouseholds()),
    select: byName<HouseholdSummary>,
    // Forgotten when the page closes, so it never starts with an old number.
    gcTime: 0,
  });
  const [creating, setCreating] = useState(false);

  if (households === undefined) {
    return error === null ? <p>Loading…</p> : <p role="alert">{failureMessage(error)}</p>;
  }
  if (households.length === 0) {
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
          {households.map((household) => (
            <li key={household.id} className="row">
              <Link to={`/households/${household.id}`}>{household.name}</Link>
              <span className="to-buy">
                {household.toBuy > 0 && `${String(household.toBuy)} to buy`}
              </span>
              <span className="role">{household.role}</span>
            </li>
          ))}
        </ul>
      </section>
      {creating && <CreateHousehold />}
    </>
  );
}
