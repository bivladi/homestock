import { useQuery } from "@tanstack/react-query";
import { useEffect, useRef, useState } from "react";
import { Link, useParams } from "react-router";

import { Confirm } from "../../shared/Confirm";
import { mayChangeAmounts, mayChangeItems } from "../../shared/permissions";
import { problemMessage } from "../../shared/problems";
import { failureMessage, unwrap } from "../../shared/queries";
import { amountText } from "./amountText";
import { ChangeList } from "./ChangeList";
import { CorrectAmount } from "./CorrectAmount";
import { entryText } from "./entryText";
import { getItem, type Household, type Item, loaded, removeItem } from "./inventoryCalls";
import { Notice } from "./Notice";
import { useBackAfterChange } from "./useBackAfterChange";
import { useEntries, useNewEntry } from "./useEntries";
import { useItemPatch } from "./useItemPatch";
import { usePlaces } from "./usePlaces";
import { useTap } from "./useTap";
import { UseOne } from "./UseOne";

/** One item: what it is, what a person can do with it, and what happened to it. */
export function ItemPage({ household }: { household: Household }) {
  const { itemId = "" } = useParams();
  const { data: item, error } = useQuery({
    queryKey: loaded.item(household.id, itemId),
    queryFn: async () => unwrap(await getItem(household.id, itemId)),
    // Forgotten when the page closes, so it never starts with an old amount.
    gcTime: 0,
  });
  const { notice, use, undo } = useTap(household.id);

  return (
    <>
      <Link to={`/households/${household.id}/items`} className="back">
        Items
      </Link>
      {item === undefined && error === null && <p>Loading…</p>}
      {item === undefined && error !== null && <p role="alert">{failureMessage(error)}</p>}
      {item !== undefined && (
        <>
          <section className="card">
            <h2>{item.name}</h2>
            <div className="row">
              <span>
                <span>{amountText(item)}</span>
                {item.low && <span className="low">low</span>}
              </span>
              {item.amount !== undefined && mayChangeAmounts(household.role) && (
                <UseOne item={item} onUse={use} />
              )}
            </div>
            <Details householdId={household.id} item={item} />
            <OnTheList key={`${item.id}-list`} household={household} item={item} />
            {mayChangeAmounts(household.role) && (
              <ChangeAmount key={item.id} householdId={household.id} item={item} />
            )}
            {mayChangeItems(household.role) && (
              <RemoveItem key={`${item.id}-remove`} household={household} item={item} />
            )}
          </section>
          <section className="card">
            <h2>Activity</h2>
            <ChangeList household={household} itemId={item.id} onUndo={undo} />
            <Notice notice={notice} />
          </section>
        </>
      )}
    </>
  );
}

/** Whether the item is to buy or on its way, or else the button for putting it on the list. */
function OnTheList({ household, item }: { household: Household; item: Item }) {
  const entries = useEntries(household.id);
  const add = useNewEntry(household.id);
  const [failure, setFailure] = useState<string>();
  const adding = useRef(false);
  const added = useRef(false);
  const link = useRef<HTMLAnchorElement>(null);
  const entry = entries.data?.find(({ itemId }) => itemId === item.id);
  const isOnTheList = entry !== undefined;

  useEffect(() => {
    // The button goes away, and the focus with it.
    if (added.current && isOnTheList && document.activeElement === document.body) {
      link.current?.focus();
    }
    added.current = false;
  }, [isOnTheList]);

  async function addToList() {
    if (adding.current) return;
    adding.current = true;
    added.current = true;
    setFailure(undefined);
    const answer = await add({ itemId: item.id });
    adding.current = false;
    if (!answer.ok) {
      added.current = false;
      setFailure(problemMessage(answer.problem));
    }
  }

  if (entry !== undefined) {
    return (
      <Link ref={link} className="on-the-list" to={`/households/${household.id}/to-buy`}>
        {entry.status === "TO_BUY" ? "To buy" : `On its way: ${entryText(entry)}`}
      </Link>
    );
  }
  if (entries.data === undefined) {
    return entries.error === null ? null : <p role="alert">{failureMessage(entries.error)}</p>;
  }
  return (
    <>
      {mayChangeItems(household.role) && (
        <div className="actions">
          <button type="button" onClick={() => void addToList()}>
            Add to list
          </button>
        </div>
      )}
      {failure !== undefined && <p role="alert">{failure}</p>}
    </>
  );
}

function ChangeAmount({ householdId, item }: { householdId: string; item: Item }) {
  const patch = useItemPatch(householdId, item);
  const [correcting, setCorrecting] = useState(false);
  const [failure, setFailure] = useState<string>();
  const correctButton = useRef<HTMLButtonElement>(null);
  const wasCorrecting = useRef(false);
  const marking = useRef(false);

  useEffect(() => {
    // Only when the focus was lost: the person may have moved on meanwhile.
    if (wasCorrecting.current && !correcting && document.activeElement === document.body) {
      correctButton.current?.focus();
    }
    wasCorrecting.current = correcting;
  }, [correcting]);

  async function mark() {
    // A second click before the answer would be based on an old version.
    if (marking.current) return;
    marking.current = true;
    setFailure(undefined);
    const problem = await patch({ runningLow: !item.runningLow });
    marking.current = false;
    if (problem !== undefined) setFailure(problemMessage(problem));
  }

  if (correcting) {
    return (
      <CorrectAmount
        householdId={householdId}
        item={item}
        onClose={() => {
          setCorrecting(false);
        }}
      />
    );
  }
  return (
    <>
      <div className="actions">
        <button
          ref={correctButton}
          type="button"
          onClick={() => {
            setFailure(undefined);
            setCorrecting(true);
          }}
        >
          Correct
        </button>
        <button type="button" onClick={() => void mark()}>
          {item.runningLow ? "Not running low" : "Running low"}
        </button>
        <Link to={`/households/${householdId}/items/${item.id}/edit`}>Edit</Link>
      </div>
      {failure !== undefined && <p role="alert">{failure}</p>}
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

function RemoveItem({ household, item }: { household: Household; item: Item }) {
  const entries = useEntries(household.id);
  const isOnTheList = entries.data?.some(({ itemId }) => itemId === item.id) === true;
  const backToItems = useBackAfterChange(household.id, `/households/${household.id}/items`);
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
      {failure !== undefined && <p role="alert">{failure}</p>}
      {asking ? (
        <Confirm
          question={`Remove ${item.name}?${isOnTheList ? " It also disappears from the list." : ""}`}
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
