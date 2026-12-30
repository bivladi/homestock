import { NavLink } from "react-router";

import { useEntries } from "./useEntries";

/** The tab "To buy" with the number of things to buy, such as "To buy 3". */
export function ToBuyTab({ householdId }: { householdId: string }) {
  const entries = useEntries(householdId);
  const count = entries.data?.filter(({ status }) => status === "TO_BUY").length ?? 0;
  return (
    <NavLink to={`/households/${householdId}/to-buy`}>
      {count === 0 ? "To buy" : `To buy ${String(count)}`}
    </NavLink>
  );
}
