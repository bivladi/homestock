import { useQuery } from "@tanstack/react-query";
import { useEffect, useRef, useState } from "react";
import { Link, useParams } from "react-router";

import { Confirm } from "../../shared/Confirm";
import { mayChangeItems } from "../../shared/permissions";
import { problemMessage } from "../../shared/problems";
import { failureMessage, unwrap } from "../../shared/queries";
import { amountText } from "./amountText";
import {
  changeItem,
  getItem,
  type Household,
  type Item,
  type ItemChanges,
  loaded,
  removeItem,
} from "./inventoryCalls";
import { ItemForm } from "./ItemForm";
import { useBackToItems } from "./useBackToItems";
import { usePlaces } from "./usePlaces";

/** One item: to change it, or only to see it. */
export function ItemPage({ household }: { household: Household }) {
  const { itemId = "" } = useParams();
  const { data: item, error } = useQuery({
    queryKey: loaded.item(household.id, itemId),
    queryFn: async () => unwrap(await getItem(household.id, itemId)),
    // Forgotten when the page closes. The form would start from the item as it was last time.
    gcTime: 0,
  });

  return (
    <>
      <Link to={`/households/${household.id}/items`} className="back">
        Items
      </Link>
      {item === undefined && error === null && <p>Loading…</p>}
      {item === undefined && error !== null && <p role="alert">{failureMessage(error)}</p>}
      {item !== undefined && (
        <section className="card">
          <h2>{item.name}</h2>
          <p>
            <span>{amountText(item)}</span>
            {item.low && <span className="low">low</span>}
          </p>
          {!mayChangeItems(household.role) && <Details householdId={household.id} item={item} />}
        </section>
      )}
      {item !== undefined && mayChangeItems(household.role) && (
        <EditItem key={item.id} household={household} item={item} />
      )}
    </>
  );
}

function Details({ householdId, item }: { householdId: string; item: Item }) {
  const places = usePlaces(householdId);
  const names = places.data?.filter(({ id }) => item.placeIds.includes(id)) ?? [];
  // Some are unknown while the places load, or when that failed. That is not the same as "none".
  const unknown = names.length < item.placeIds.length;
  return (
    <dl className="details">
      <dt>Minimum</dt>
      <dd>{item.minimum}</dd>
      <dt>Places</dt>
      <dd>
        {unknown && places.isFetching ? (
          "Loading…"
        ) : unknown && places.error !== null ? (
          <span role="alert">{failureMessage(places.error)}</span>
        ) : names.length === 0 ? (
          "none"
        ) : (
          names.map(({ name }) => name).join(", ")
        )}
      </dd>
    </dl>
  );
}

function sameIds(a: string[], b: string[]): boolean {
  return a.length === b.length && a.every((id) => b.includes(id));
}

function EditItem({ household, item }: { household: Household; item: Item }) {
  // What the person saw when they started. A newer item must not be overwritten with their change.
  const [seen] = useState(item);
  const backToItems = useBackToItems(household.id);
  const [asking, setAsking] = useState(false);
  const [removing, setRemoving] = useState(false);
  const [failure, setFailure] = useState<string>();
  const removeButton = useRef<HTMLButtonElement>(null);
  const wasAsking = useRef(false);

  useEffect(() => {
    // Only when the focus was lost: the person may have moved on meanwhile.
    if (wasAsking.current && !asking && document.activeElement === document.body) {
      removeButton.current?.focus();
    }
    wasAsking.current = asking || removing;
  }, [asking, removing]);

  async function remove() {
    setAsking(false);
    setRemoving(true);
    setFailure(undefined);
    const answer = await removeItem(household.id, item.id);
    setRemoving(false);
    if (answer.ok) {
      void backToItems();
    } else {
      setFailure(problemMessage(answer.problem));
    }
  }

  return (
    <>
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
          void backToItems();
          return undefined;
        }}
      />
      {failure !== undefined && <p role="alert">{failure}</p>}
      {asking ? (
        <Confirm
          question={`Remove ${item.name}?`}
          yes="Remove"
          onYes={() => void remove()}
          onNo={() => {
            setAsking(false);
          }}
        />
      ) : (
        <button
          ref={removeButton}
          type="button"
          className="quiet"
          disabled={removing}
          onClick={() => {
            setAsking(true);
          }}
        >
          Remove item
        </button>
      )}
    </>
  );
}
