import { useEffect, useState } from "react";

import { getMe, type Me, signInUrl, signOut } from "./api";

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

  return (
    <main>
      <h1>Homestock</h1>
      {state.kind === "signedOut" && (
        <>
          <p>Keep track of what your household has at home.</p>
          <a href={signInUrl(window.location.pathname + window.location.search)}>Sign in</a>
        </>
      )}
      {state.kind === "signedIn" && (
        <>
          <p>Signed in as {state.me.name}</p>
          <button type="button" onClick={() => void signOut()}>
            Sign out
          </button>
        </>
      )}
      {state.kind === "failed" && <p role="alert">Something went wrong. Try again later.</p>}
    </main>
  );
}
