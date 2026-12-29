import { useRef } from "react";
import { Link } from "react-router";

import { mayChangeItems } from "../../shared/permissions";
import { useAddKey } from "./addKey";
import { addItem, type Household, type NewItem } from "./inventoryCalls";
import { ItemForm } from "./ItemForm";
import { useBackAfterChange } from "./useBackAfterChange";

const PRESET_MINIMUM = 2;

export function NewItemPage({ household }: { household: Household }) {
  const keys = useAddKey();
  const backToItems = useBackAfterChange(household.id, `/households/${household.id}/items`);
  // An earlier try got no answer, so the item may exist already.
  const answerLost = useRef(false);

  return (
    <>
      <Link to={`/households/${household.id}/items`} className="back">
        Items
      </Link>
      <h2>New item</h2>
      {mayChangeItems(household.role) ? (
        <ItemForm
          householdId={household.id}
          initial={{ name: "", unit: "", minimum: PRESET_MINIMUM, placeIds: [] }}
          withAmount
          submitLabel="Add item"
          onSubmit={async ({ unit, ...values }) => {
            const item: NewItem = { ...values, ...(unit === "" ? {} : { unit }) };
            const answer = await addItem(household.id, keys.keyFor(item), item);
            if (answer.ok) {
              void backToItems();
              return undefined;
            }
            const problem = answer.problem;
            if (problem.code === "unreachable") {
              answerLost.current = true;
              return { ...problem, code: "unreachable-try-again" };
            }
            if (problem.code === "name-taken" && answerLost.current) {
              return {
                ...problem,
                detail:
                  "This name is already in use. Your first try may have been saved: check the list.",
              };
            }
            return problem;
          }}
        />
      ) : (
        <p>Your role does not allow this.</p>
      )}
    </>
  );
}
