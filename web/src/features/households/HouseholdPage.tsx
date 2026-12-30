import { useEffect, useRef, useState } from "react";
import { Link, Navigate, NavLink, Route, Routes, useLocation, useParams } from "react-router";

import type { Me } from "../../shared/api";
import { Activity } from "../inventory/Activity";
import { EditItemPage } from "../inventory/EditItemPage";
import { ItemPage } from "../inventory/ItemPage";
import { Items } from "../inventory/Items";
import { NewItemPage } from "../inventory/NewItemPage";
import { Places } from "../inventory/Places";
import { ToBuy } from "../inventory/ToBuy";
import { ToBuyTab } from "../inventory/ToBuyTab";
import { getHousehold, type Household } from "./householdCalls";
import { HouseholdSettings } from "./HouseholdSettings";

type Loaded = { kind: "notFound" } | { kind: "failed" } | { kind: "loaded"; household: Household };

// Each answer remembers the id it is for, so another id shows "Loading…", not the old household.
type State = { kind: "loading" } | Loaded;

/** The heading and the tabs of a household, with the page of the current tab. */
export function HouseholdPage({ me }: { me: Me }) {
  const { id = "" } = useParams();
  const { pathname } = useLocation();
  const [answered, setAnswered] = useState<Loaded & { for: string }>();
  const state: State = answered?.for === id ? answered : { kind: "loading" };

  // The household on the page now. A late answer for another one is dropped.
  const shownId = useRef(id);

  useEffect(() => {
    let current = true;
    shownId.current = id;
    void getHousehold(id).then((answer) => {
      // An answer for a household the page has left is dropped.
      if (!current) return;
      if (answer.ok) {
        setAnswered({ kind: "loaded", household: answer.data, for: id });
      } else {
        setAnswered({ kind: answer.problem.status === 404 ? "notFound" : "failed", for: id });
      }
    });
    return () => {
      current = false;
    };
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
        <>
          <h1>{state.household.name}</h1>
          <nav className="tabs" aria-label="Household">
            <ToBuyTab householdId={id} />
            {/* Places belong to this tab too, though their address does not start with "items". */}
            <Link
              to={`/households/${id}/items`}
              aria-current={/\/(items|places)(\/|$)/.test(pathname) ? "page" : undefined}
            >
              Items
            </Link>
            <NavLink to={`/households/${id}/activity`}>Activity</NavLink>
            <NavLink to={`/households/${id}/settings`}>Settings</NavLink>
          </nav>
          <Routes>
            <Route index element={<Navigate to={`/households/${id}/to-buy`} replace />} />
            <Route path="to-buy" element={<ToBuy key={id} household={state.household} />} />
            <Route path="items" element={<Items key={id} household={state.household} />} />
            <Route
              path="items/new"
              element={<NewItemPage key={id} household={state.household} />}
            />
            <Route path="items/:itemId" element={<ItemPage household={state.household} />} />
            <Route
              path="items/:itemId/edit"
              element={<EditItemPage household={state.household} />}
            />
            <Route path="places" element={<Places key={id} household={state.household} />} />
            <Route path="activity" element={<Activity key={id} household={state.household} />} />
            <Route
              path="settings"
              element={
                <HouseholdSettings
                  key={id}
                  household={state.household}
                  me={me}
                  onChanged={(household) => {
                    // An answer for a household the page has left is dropped.
                    if (shownId.current === household.id) {
                      setAnswered({ kind: "loaded", household, for: household.id });
                    }
                  }}
                />
              }
            />
            <Route path="*" element={<p>This page does not exist.</p>} />
          </Routes>
        </>
      )}
    </>
  );
}
