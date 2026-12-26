import { type SyntheticEvent, useEffect, useId, useRef, useState } from "react";

import type { components } from "../../generated/api";
import {
  assignableRoles,
  mayManage,
  mayManageInvitations,
  type Role,
} from "../../shared/permissions";
import { problemMessage } from "../../shared/problems";
import {
  listInvitations,
  type PendingInvitation,
  revokeInvitation,
  sendInvitation,
} from "./invitationCalls";

type Household = components["schemas"]["Household"];

const DAY = 24 * 60 * 60 * 1000;

function daysLeft(expiresAt: string): string {
  const days = Math.max(1, Math.ceil((Date.parse(expiresAt) - Date.now()) / DAY));
  return days === 1 ? "1 day" : `${String(days)} days`;
}

/** Inviting people, and the invitations nobody has accepted yet. Only for admins and owners. */
export function Invitations({ household }: { household: Household }) {
  return mayManageInvitations(household.role) ? <ManageInvitations household={household} /> : null;
}

function ManageInvitations({ household }: { household: Household }) {
  const [invitations, setInvitations] = useState<PendingInvitation[]>();
  const [failure, setFailure] = useState<string>();
  const [revoking, setRevoking] = useState<ReadonlySet<string>>(new Set());
  const heading = useRef<HTMLHeadingElement>(null);
  // What gets the focus after the next render, when its button is back.
  const focusNext = useRef<HTMLElement | null>(null);

  useEffect(() => {
    let current = true;
    void listInvitations(household.id).then((answer) => {
      if (!current) return;
      if (answer.ok) {
        // One sent while the list was loading is already here.
        setInvitations((sent = []) => [
          ...sent,
          ...answer.data.filter((one) => sent.every((other) => other.email !== one.email)),
        ]);
      } else {
        setFailure(problemMessage(answer.problem));
      }
    });
    return () => {
      current = false;
    };
  }, [household.id]);

  useEffect(() => {
    const next = focusNext.current;
    focusNext.current = null;
    // Only when the focus was lost: the person may have moved on meanwhile.
    if (document.activeElement === document.body) next?.focus();
  }, [revoking]);

  async function revoke(invitation: PendingInvitation, button: HTMLButtonElement) {
    setFailure(undefined);
    setRevoking((all) => new Set(all).add(invitation.id));
    const answer = await revokeInvitation(household.id, invitation.id);
    focusNext.current = answer.ok ? heading.current : button;
    setRevoking((all) => new Set([...all].filter((id) => id !== invitation.id)));
    if (answer.ok) {
      setInvitations((list) => list?.filter((one) => one.id !== invitation.id));
    } else {
      setFailure(problemMessage(answer.problem));
    }
  }

  return (
    <section className="card">
      <h2 ref={heading} tabIndex={-1}>
        Pending invitations
      </h2>
      {invitations === undefined && failure === undefined && <p>Loading…</p>}
      {invitations?.length === 0 && <p>No pending invitations.</p>}
      {invitations !== undefined && invitations.length > 0 && (
        <ul className="member-list">
          {invitations.map((invitation) => (
            <li key={invitation.id} aria-label={invitation.email}>
              <span className="member-name">{invitation.email}</span>
              <span className="role">
                {invitation.role}, {daysLeft(invitation.expiresAt)}
              </span>
              {mayManage(household.role, invitation.role) && (
                <button
                  type="button"
                  className="quiet"
                  aria-label={`Revoke invitation to ${invitation.email}`}
                  disabled={revoking.has(invitation.id)}
                  onClick={(event) => void revoke(invitation, event.currentTarget)}
                >
                  Revoke
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
      {failure !== undefined && <p role="alert">{failure}</p>}
      <InviteForm
        household={household}
        onSent={(invitation) => {
          // The server has revoked an older one to the same address.
          setInvitations((list = []) => [
            invitation,
            ...list.filter((one) => one.email !== invitation.email),
          ]);
        }}
      />
    </section>
  );
}

function InviteForm({
  household,
  onSent,
}: {
  household: Household;
  onSent: (invitation: PendingInvitation) => void;
}) {
  const id = useId();
  const [email, setEmail] = useState("");
  const [role, setRole] = useState<Role>("MEMBER");
  const [emailError, setEmailError] = useState<string>();
  const [failure, setFailure] = useState<string>();
  const [sentTo, setSentTo] = useState<string>();
  const [sending, setSending] = useState(false);
  const emailField = useRef<HTMLInputElement>(null);
  const button = useRef<HTMLButtonElement>(null);
  // What gets the focus after the next render, when the button is back.
  const focusNext = useRef<HTMLElement | null>(null);

  useEffect(() => {
    if (sending) return;
    const next = focusNext.current;
    focusNext.current = null;
    if (document.activeElement === document.body) next?.focus();
  }, [sending]);

  async function submit(event: SyntheticEvent) {
    event.preventDefault();
    if (sending) return;
    setEmailError(undefined);
    setFailure(undefined);
    setSentTo(undefined);
    if (email.trim() === "") {
      setEmailError("Enter an email address.");
      return;
    }
    setSending(true);
    const answer = await sendInvitation(household.id, email.trim(), role);
    const fieldNext = answer.ok || answer.problem.field === "email";
    focusNext.current = fieldNext ? emailField.current : button.current;
    setSending(false);
    if (answer.ok) {
      setEmail("");
      setSentTo(answer.data.email);
      onSent(answer.data);
    } else if (answer.problem.field === "email") {
      setEmailError(answer.problem.detail ?? "Check this field.");
    } else {
      setFailure(problemMessage(answer.problem));
    }
  }

  return (
    <form className="form" onSubmit={(event) => void submit(event)} noValidate>
      <label htmlFor={`${id}-email`}>Email</label>
      <input
        ref={emailField}
        id={`${id}-email`}
        type="email"
        autoComplete="off"
        value={email}
        aria-invalid={emailError !== undefined}
        aria-describedby={emailError === undefined ? undefined : `${id}-email-error`}
        onChange={(event) => {
          setEmail(event.target.value);
        }}
      />
      {emailError !== undefined && (
        <p className="field-error" id={`${id}-email-error`}>
          {emailError}
        </p>
      )}
      <label htmlFor={`${id}-role`}>Role</label>
      <select
        id={`${id}-role`}
        value={role}
        onChange={(event) => {
          setRole(event.target.value as Role);
        }}
      >
        {assignableRoles(household.role).map((one) => (
          <option key={one}>{one}</option>
        ))}
      </select>
      {failure !== undefined && <p role="alert">{failure}</p>}
      {sentTo !== undefined && <p role="status">Invited {sentTo}.</p>}
      <button ref={button} type="submit" disabled={sending}>
        Invite
      </button>
    </form>
  );
}
