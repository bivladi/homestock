import { useEffect, useId, useRef, useState } from "react";
import { useNavigate } from "react-router";

import type { components } from "../../generated/api";
import type { Me } from "../../shared/api";
import { assignableRoles, mayManage, type Role } from "../../shared/permissions";
import { problemMessage } from "../../shared/problems";
import { changeMemberRole, listMembers, type Member, removeMember } from "./memberCalls";

type Household = components["schemas"]["Household"];

type Asking = { kind: "remove"; member: Member } | { kind: "leave" } | undefined;

/** Who belongs to the household, with role changes, removal and leaving where allowed. */
export function Members({ household, me }: { household: Household; me: Me }) {
  const navigate = useNavigate();
  const [members, setMembers] = useState<Member[]>();
  const [failure, setFailure] = useState<string>();
  const [asking, setAsking] = useState<Asking>();
  const [savedFor, setSavedFor] = useState<string>();
  // Changes being saved, by user id, with the new role if there is one. Their controls are off, so
  // two answers for one member cannot arrive in the wrong order.
  const [saving, setSaving] = useState<ReadonlyMap<string, Role | undefined>>(new Map());
  const heading = useRef<HTMLHeadingElement>(null);
  const leaveButton = useRef<HTMLButtonElement>(null);
  // The button that opened the "Remove" question.
  const opener = useRef<HTMLButtonElement>(null);
  // What gets the focus after the next render, when its button or select is back.
  const focusNext = useRef<() => HTMLElement | null>(undefined);
  const mounted = useRef(true);
  const myRole = household.role;

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  useEffect(() => {
    const next = focusNext.current?.();
    focusNext.current = undefined;
    // Only when the focus was lost: the person may have moved on meanwhile.
    if (document.activeElement === document.body) next?.focus();
  }, [asking, saving]);

  function started(userId: string, role?: Role) {
    setFailure(undefined);
    setSavedFor(undefined);
    setSaving((all) => new Map(all).set(userId, role));
  }

  function finished(userId: string, focus: () => HTMLElement | null) {
    focusNext.current = focus;
    setSaving((all) => new Map([...all].filter(([id]) => id !== userId)));
  }

  function cancel(focus: () => HTMLElement | null) {
    focusNext.current = focus;
    setAsking(undefined);
  }

  useEffect(() => {
    let current = true;
    void listMembers(household.id).then((answer) => {
      if (!current) return;
      if (answer.ok) {
        setMembers(answer.data);
      } else {
        setFailure(problemMessage(answer.problem));
      }
    });
    return () => {
      current = false;
    };
  }, [household.id]);

  async function changeRole(member: Member, role: Role, select: HTMLSelectElement) {
    started(member.userId, role);
    const answer = await changeMemberRole(household.id, member.userId, role);
    finished(member.userId, () => select);
    if (!answer.ok) {
      setFailure(problemMessage(answer.problem));
      return;
    }
    setMembers((list) => list?.map((m) => (m.userId === member.userId ? answer.data : m)));
    setSavedFor(member.userId);
  }

  async function remove(member: Member) {
    const button = opener.current;
    started(member.userId);
    setAsking(undefined);
    const answer = await removeMember(household.id, member.userId);
    finished(member.userId, () => (answer.ok ? heading.current : button));
    if (!answer.ok) {
      setFailure(problemMessage(answer.problem));
      return;
    }
    setMembers((list) => list?.filter((m) => m.userId !== member.userId));
  }

  async function leave() {
    started(me.id);
    setAsking(undefined);
    const answer = await removeMember(household.id, me.id);
    if (answer.ok) {
      // Someone who opened another page meanwhile stays there.
      if (mounted.current) void navigate("/");
      return;
    }
    finished(me.id, () => leaveButton.current);
    setFailure(problemMessage(answer.problem));
  }

  return (
    <section className="card members">
      <h2 ref={heading} tabIndex={-1}>
        Members
      </h2>
      {members === undefined && failure === undefined && <p>Loading…</p>}
      {members !== undefined && (
        <ul className="member-list">
          {members.map((member) => {
            const isMe = member.userId === me.id;
            const controls = !isMe && mayManage(myRole, member.role);
            const busy = saving.has(member.userId);
            const nameId = `member-${member.userId}`;
            return (
              <li key={member.userId} aria-labelledby={nameId}>
                <span className="member-name">
                  <span id={nameId}>{member.name}</span>
                  {isMe && " (you)"}
                </span>
                {controls ? (
                  <select
                    aria-label={`Role of ${member.name}`}
                    value={saving.get(member.userId) ?? member.role}
                    disabled={busy}
                    onChange={(event) =>
                      void changeRole(member, event.target.value as Role, event.currentTarget)
                    }
                  >
                    {/* The member's current role stays listed even if it cannot be given. */}
                    {assignableRoles(myRole).includes(member.role) ? null : (
                      <option>{member.role}</option>
                    )}
                    {assignableRoles(myRole).map((role) => (
                      <option key={role}>{role}</option>
                    ))}
                  </select>
                ) : (
                  <span className="member-role">{member.role}</span>
                )}
                {controls && (
                  <button
                    type="button"
                    className="quiet"
                    aria-label={`Remove ${member.name}`}
                    disabled={busy}
                    onClick={(event) => {
                      opener.current = event.currentTarget;
                      setAsking({ kind: "remove", member });
                    }}
                  >
                    Remove
                  </button>
                )}
                {savedFor === member.userId && <span role="status">Saved.</span>}
                {asking?.kind === "remove" && asking.member.userId === member.userId && (
                  <Confirm
                    question={`Remove ${member.name}?`}
                    yes="Remove"
                    onYes={() => void remove(member)}
                    onNo={() => {
                      cancel(() => opener.current);
                    }}
                  />
                )}
              </li>
            );
          })}
        </ul>
      )}
      {failure !== undefined && <p role="alert">{failure}</p>}
      {asking?.kind === "leave" ? (
        <Confirm
          question={`Leave ${household.name}?`}
          yes="Leave"
          onYes={() => void leave()}
          onNo={() => {
            cancel(() => leaveButton.current);
          }}
        />
      ) : (
        <button
          ref={leaveButton}
          type="button"
          disabled={saving.has(me.id)}
          className="quiet"
          onClick={() => {
            setAsking({ kind: "leave" });
          }}
        >
          Leave household
        </button>
      )}
    </section>
  );
}

function Confirm({
  question,
  yes,
  onYes,
  onNo,
}: {
  question: string;
  yes: string;
  onYes: () => void;
  onNo: () => void;
}) {
  const questionId = useId();
  const cancelButton = useRef<HTMLButtonElement>(null);

  // Keyboard and screen reader users land on the question, on its safe answer.
  useEffect(() => {
    cancelButton.current?.focus();
  }, []);

  return (
    <div className="confirm" role="group" aria-labelledby={questionId}>
      <p id={questionId}>{question}</p>
      <button type="button" onClick={onYes}>
        {yes}
      </button>
      <button ref={cancelButton} type="button" className="quiet" onClick={onNo}>
        Cancel
      </button>
    </div>
  );
}
