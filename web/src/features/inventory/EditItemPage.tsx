import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Link, useParams } from "react-router";

import { mayChangeItems } from "../../shared/permissions";
import { failureMessage, unwrap } from "../../shared/queries";
import {
  changeItem,
  getItem,
  type Household,
  type Item,
  type ItemChanges,
  loaded,
} from "./inventoryCalls";
import { ItemForm } from "./ItemForm";
import { useBackAfterChange } from "./useBackAfterChange";

/** The form for name, unit, minimum and places. The amount is corrected on the item's own page. */
export function EditItemPage({ household }: { household: Household }) {
  const { itemId = "" } = useParams();
  const { data, error, isFetchedAfterMount } = useQuery({
    queryKey: loaded.item(household.id, itemId),
    queryFn: async () => unwrap(await getItem(household.id, itemId)),
    gcTime: 0,
  });
  // The form starts once, so it waits for the item as it is now.
  const item = isFetchedAfterMount ? data : undefined;

  return (
    <>
      <Link to={`/households/${household.id}/items/${itemId}`} className="back">
        {item?.name ?? "Item"}
      </Link>
      {!mayChangeItems(household.role) ? (
        <p>Your role does not allow this.</p>
      ) : item !== undefined ? (
        <>
          <h2>Edit {item.name}</h2>
          <EditItem key={item.id} household={household} item={item} />
        </>
      ) : error !== null ? (
        <p role="alert">{failureMessage(error)}</p>
      ) : (
        <p>Loading…</p>
      )}
    </>
  );
}

function sameIds(a: string[], b: string[]): boolean {
  return a.length === b.length && a.every((id) => b.includes(id));
}

function EditItem({ household, item }: { household: Household; item: Item }) {
  // What the person saw when they started. A newer item must not be overwritten with their change.
  const [seen] = useState(item);
  const queryClient = useQueryClient();
  const backToItem = useBackAfterChange(
    household.id,
    `/households/${household.id}/items/${item.id}`,
  );
  return (
    <ItemForm
      householdId={household.id}
      initial={{ ...seen, unit: seen.unit ?? "" }}
      withAmount={false}
      submitLabel="Save"
      onSubmit={async (values) => {
        const changes: ItemChanges = { version: seen.version };
        if (values.name !== seen.name) changes.name = values.name;
        if (values.unit !== (seen.unit ?? "")) changes.unit = values.unit;
        if (values.minimum !== seen.minimum) changes.minimum = values.minimum;
        if (!sameIds(values.placeIds, seen.placeIds)) changes.placeIds = values.placeIds;
        const answer = await changeItem(household.id, seen.id, changes);
        if (!answer.ok) return answer.problem;
        // The item's page shows it at once.
        queryClient.setQueryData<Item>(loaded.item(household.id, item.id), answer.data);
        void backToItem();
        return undefined;
      }}
    />
  );
}
