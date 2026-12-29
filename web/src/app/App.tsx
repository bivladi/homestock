import { useEffect, useState } from "react";
import { QueryClientProvider } from "@tanstack/react-query";
import { BrowserRouter, Route, Routes } from "react-router";

import { getMe, type Me, signInUrl } from "../shared/api";
import { Home } from "../features/households/Home";
import { HouseholdPage } from "../features/households/HouseholdPage";
import { InvitationPage } from "../features/invitations/InvitationPage";
import { takeTokenFromAddress } from "../features/invitations/invitationToken";
import { newQueryClient } from "../shared/queries";
import { Layout } from "./Layout";

type State =
  { kind: "loading" } | { kind: "signedOut" } | { kind: "signedIn"; me: Me } | { kind: "failed" };

export function App() {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [queryClient] = useState(newQueryClient);

  useEffect(() => {
    // Before anything can fail: the token of an invitation must not stay in the address.
    takeTokenFromAddress();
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
      <QueryClientProvider client={queryClient}>
        <BrowserRouter>
          <Routes>
            <Route element={<Layout me={state.me} />}>
              <Route path="/" element={<Home />} />
              <Route path="/households/:id/*" element={<HouseholdPage me={state.me} />} />
              <Route path="/invitation" element={<InvitationPage me={state.me} />} />
              <Route path="*" element={<p>This page does not exist.</p>} />
            </Route>
          </Routes>
        </BrowserRouter>
      </QueryClientProvider>
    );
  }
  if (state.kind === "signedOut") {
    return (
      <BrowserRouter>
        <Routes>
          <Route
            path="/invitation"
            element={
              <main>
                <InvitationPage me={null} />
              </main>
            }
          />
          <Route path="*" element={<Welcome signedOut />} />
        </Routes>
      </BrowserRouter>
    );
  }
  return <Welcome failed={state.kind === "failed"} />;
}

function Welcome({ signedOut = false, failed = false }: { signedOut?: boolean; failed?: boolean }) {
  return (
    <main className="welcome">
      <h1>Homestock</h1>
      {signedOut && (
        <>
          <p>Keep track of what your household has at home.</p>
          <a href={signInUrl(window.location.pathname + window.location.search)}>Sign in</a>
        </>
      )}
      {failed && <p role="alert">Something went wrong. Try again later.</p>}
    </main>
  );
}
