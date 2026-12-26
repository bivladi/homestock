import { Link, Outlet } from "react-router";

import { type Me, signOut } from "../shared/api";

/** The header on every page for a signed-in user. */
export function Layout({ me }: { me: Me }) {
  return (
    <>
      <header className="header">
        <Link to="/" className="brand">
          Homestock
        </Link>
        <span className="user">{me.name}</span>
        <button type="button" className="quiet" onClick={() => void signOut()}>
          Sign out
        </button>
      </header>
      <main>
        <Outlet />
      </main>
    </>
  );
}
