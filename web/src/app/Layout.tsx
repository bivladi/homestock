import { Link, Outlet } from "react-router";

import { forgetToken } from "../features/invitations/invitationToken";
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
        <button
          type="button"
          className="quiet"
          onClick={() => {
            // The next person at this computer must not see it.
            forgetToken();
            void signOut();
          }}
        >
          Sign out
        </button>
      </header>
      <main>
        <Outlet />
      </main>
    </>
  );
}
