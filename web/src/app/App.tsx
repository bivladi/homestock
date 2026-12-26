import { useEffect, useState } from "react";
import { BrowserRouter, Route, Routes } from "react-router";

import { getMe, type Me, signInUrl } from "../shared/api";
import { Home } from "../features/households/Home";
import { HouseholdPage } from "../features/households/HouseholdPage";
import { Layout } from "./Layout";

type State =
  { kind: "loading" } | { kind: "signedOut" } | { kind: "signedIn"; me: Me } | { kind: "failed" };

export function App() {
  const [state, setState] = useState<State>({ kind: "loading" });

  useEffect(() => {
    getMe().then(
      (me) => {
        setState(me === null ? { kind: "signedOut" } : { kind: "signedIn", me });
      },
      () => {
        setState({ kind: "failed" });
      },
    );
  }, []);

  if (state.kind === "signedIn") {
    return (
      <BrowserRouter>
        <Routes>
          <Route element={<Layout me={state.me} />}>
            <Route path="/" element={<Home />} />
            <Route path="/households/:id" element={<HouseholdPage me={state.me} />} />
            <Route path="*" element={<p>This page does not exist.</p>} />
          </Route>
        </Routes>
      </BrowserRouter>
    );
  }
  return (
    <main className="welcome">
      <h1>Homestock</h1>
      {state.kind === "signedOut" && (
        <>
          <p>Keep track of what your household has at home.</p>
          <a href={signInUrl(window.location.pathname + window.location.search)}>Sign in</a>
        </>
      )}
      {state.kind === "failed" && <p role="alert">Something went wrong. Try again later.</p>}
    </main>
  );
}
