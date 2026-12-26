import { useEffect, useState } from "react";
import { useNavigate } from "react-router";

import { type Me, signInUrl } from "../../shared/api";
import type { Problem } from "../../shared/client";
import { problemMessage } from "../../shared/problems";
import { acceptInvitation, type InvitationPreview, previewInvitation } from "./invitationCalls";
import { forgetToken, storedToken, takeTokenFromAddress } from "./invitationToken";

function takeToken(): string | null {
  takeTokenFromAddress();
  return storedToken();
}

/** Where the link of an invitation leads. Without a signed-in user, it asks to sign in first. */
export function InvitationPage({ me }: { me: Me | null }) {
  const [token, setToken] = useState(takeToken);

  // Another link opened in this tab only changes the part after #, without loading the page.
  useEffect(() => {
    const onHashChange = () => {
      setToken(takeToken());
    };
    window.addEventListener("hashchange", onHashChange);
    return () => {
      window.removeEventListener("hashchange", onHashChange);
    };
  }, []);

  return (
    <section className="card">
      <h1>Invitation</h1>
      {token === null && <p>Open the link from your invitation email again.</p>}
      {token !== null && me === null && (
        <>
          <p>
            You have an invitation to a household. Sign in or register with the email address it was
            sent to.
          </p>
          <a href={signInUrl("/invitation")}>Sign in</a>
        </>
      )}
      {token !== null && me !== null && <Offer key={token} token={token} me={me} />}
    </section>
  );
}

function forgetIfNotValid(token: string, problem: Problem) {
  if (problem.code === "invitation-not-valid") forgetToken(token);
}

function Offer({ token, me }: { token: string; me: Me }) {
  const navigate = useNavigate();
  const [preview, setPreview] = useState<InvitationPreview>();
  const [problem, setProblem] = useState<Problem>();
  const [accepting, setAccepting] = useState(false);
  const notValid = problem?.code === "invitation-not-valid";

  useEffect(() => {
    let current = true;
    void previewInvitation(token).then((answer) => {
      if (!current) return;
      if (answer.ok) {
        setPreview(answer.data);
      } else {
        forgetIfNotValid(token, answer.problem);
        setProblem(answer.problem);
      }
    });
    return () => {
      current = false;
    };
  }, [token]);

  async function accept() {
    setProblem(undefined);
    setAccepting(true);
    const answer = await acceptInvitation(token);
    setAccepting(false);
    if (!answer.ok) {
      forgetIfNotValid(token, answer.problem);
      setProblem(answer.problem);
      return;
    }
    forgetToken(token);
    void navigate(`/households/${answer.data.householdId}`);
  }

  return (
    <>
      {preview === undefined && problem === undefined && <p>Loading…</p>}
      {preview !== undefined && !notValid && (
        <>
          <p>
            {`${preview.invitedBy} invited you to "${preview.householdName}" as ${preview.role}`}
          </p>
          {me.email?.toLowerCase() === preview.email ? (
            <button type="button" disabled={accepting} onClick={() => void accept()}>
              Accept
            </button>
          ) : (
            <p role="alert">
              This invitation is for {preview.email}. Sign out and sign in with that address. Then
              open the link from the email again.
            </p>
          )}
        </>
      )}
      {problem !== undefined && <p role="alert">{problemMessage(problem)}</p>}
    </>
  );
}
