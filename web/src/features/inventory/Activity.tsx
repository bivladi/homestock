import { ChangeList } from "./ChangeList";
import type { Household } from "./inventoryCalls";
import { Notice } from "./Notice";
import { useTap } from "./useTap";

/** The tab "Activity": what happened to the items of a household. */
export function Activity({ household }: { household: Household }) {
  const { notice, undo } = useTap(household.id);
  return (
    <section className="card">
      <h2>Activity</h2>
      <ChangeList household={household} onUndo={undo} />
      <Notice notice={notice} />
    </section>
  );
}
