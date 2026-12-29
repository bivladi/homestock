import { useQuery } from "@tanstack/react-query";
import { useId, useState } from "react";
import { Link } from "react-router";

import { byName, compareNames } from "../../shared/byName";
import { mayChangeAmounts, mayChangeItems } from "../../shared/permissions";
import { failureMessage, unwrap } from "../../shared/queries";
import { amountText } from "./amountText";
import { type Household, type Item, listItems, loaded } from "./inventoryCalls";
import { Notice } from "./Notice";
import { UseOne } from "./UseOne";
import { usePlaces } from "./usePlaces";
import { useTap } from "./useTap";

/** As the server compares names: case, spaces in a row and the way "é" is stored do not matter. */
function comparable(text: string): string {
  return text.normalize("NFC").replace(/\s+/g, " ").trim().toLowerCase();
}

/** The tab "Items": all of them, with search and filters. */
export function Items({ household }: { household: Household }) {
  const id = useId();
  const items = useQuery({
    queryKey: loaded.items(household.id),
    queryFn: async () => unwrap(await listItems(household.id)),
    select: byName<Item>,
  });
  const places = usePlaces(household.id);
  const { notice, use, undo } = useTap(household.id);
  const [search, setSearch] = useState("");
  const [placeId, setPlaceId] = useState("");
  const [lowOnly, setLowOnly] = useState(false);

  const placeNames = new Map(places.data?.map((place) => [place.id, place.name]));
  // A place that somebody removed no longer filters.
  const place = placeNames.has(placeId) ? placeId : "";
  const wanted = comparable(search);
  const found = items.data?.filter(
    (item) =>
      comparable(item.name).includes(wanted) &&
      (place === "" || item.placeIds.includes(place)) &&
      (!lowOnly || item.low),
  );
  const base = `/households/${household.id}`;

  return (
    <section className="card">
      <div className="row">
        <h2>Items</h2>
        <span className="links">
          <Link to={`${base}/places`}>Places</Link>
          {mayChangeItems(household.role) && <Link to={`${base}/items/new`}>Add item</Link>}
        </span>
      </div>
      {items.data === undefined && items.error === null && <p>Loading…</p>}
      {items.error !== null && <p role="alert">{failureMessage(items.error)}</p>}
      {items.data?.length === 0 && <p>No items yet.</p>}
      {items.data !== undefined && items.data.length > 0 && (
        <>
          <div className="filters">
            <div>
              <label htmlFor={`${id}-search`}>Search</label>
              <input
                id={`${id}-search`}
                type="search"
                value={search}
                autoComplete="off"
                onChange={(event) => {
                  setSearch(event.target.value);
                }}
              />
            </div>
            <div>
              <label htmlFor={`${id}-place`}>Place</label>
              <select
                id={`${id}-place`}
                value={place}
                onChange={(event) => {
                  setPlaceId(event.target.value);
                }}
              >
                <option value="">All places</option>
                {places.data?.map(({ id: value, name }) => (
                  <option key={value} value={value}>
                    {name}
                  </option>
                ))}
              </select>
            </div>
            <label className="choice">
              <input
                type="checkbox"
                checked={lowOnly}
                onChange={(event) => {
                  setLowOnly(event.target.checked);
                }}
              />
              Low only
            </label>
          </div>
          {found?.length === 0 && <p>Nothing found.</p>}
          <ul className="list">
            {found?.map((item) => {
              const where = item.placeIds
                .flatMap((one) => placeNames.get(one) ?? [])
                .sort(compareNames);
              return (
                <li key={item.id}>
                  <div className="row">
                    <Link to={`${base}/items/${item.id}`}>{item.name}</Link>
                    <span className="amount">
                      {amountText(item)}
                      {item.low && <span className="low">low</span>}
                    </span>
                    {item.amount !== undefined && mayChangeAmounts(household.role) && (
                      <UseOne item={item} onUse={use} />
                    )}
                  </div>
                  {where.length > 0 && <span className="where">{where.join(", ")}</span>}
                </li>
              );
            })}
          </ul>
        </>
      )}
      <Notice notice={notice} onUndo={undo} />
    </section>
  );
}
