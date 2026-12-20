import { useEffect, useId, useRef, useState } from "react";
import { useNavigate } from "react-router";

import type { Me } from "./api";
import {
  assignableRoles,
  changeMemberRole,
  type Household,
  listMembers,
  type Member,
  mayManage,
  removeMember,
  type Role,
} from "./households";
import { problemMessage } from "./problems";

type Asking = { kind: "remove"; member: Member } | { kind: "leave" } | undefined;

/** Who belongs to the household, with role changes, removal and leaving where allowed. */
export function Members({ household, me }: { household: Household; me: Me }) {
  const navigate = useNavigate();
  const [members, setMembers] = useState<Member[]>();
  const [failure, setFailure] = useState<string>();
  const [asking, setAsking] = useState<Asking>();
  const [savedFor, setSavedFor] = useState<string>();
  // Where focus goes back to when a question is cancelled.
  const opener = useRef<HTMLButtonElement | null>(null);
  const leaveButton = useRef<HTMLButtonElement>(null);
  const focusBack = useRef<"leave" | "opener">(undefined);
  const myRole = household.role;

  useEffect(() => {
    if (asking !== undefined || focusBack.current === undefined) return;
    (focusBack.current === "leave" ? leaveButton.current : opener.current)?.focus();
    focusBack.current = undefined;
  }, [asking]);

  function cancel(back: "leave" | "opener") {
    focusBack.current = back;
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

  async function changeRole(member: Member, role: Role) {
    setFailure(undefined);
    setSavedFor(undefined);
    const answer = await changeMemberRole(household.id, member.userId, role);
    if (!answer.ok) {
      setFailure(problemMessage(answer.problem));
      return;
    }
    setMembers((list) => list?.map((m) => (m.userId === member.userId ? answer.data : m)));
    setSavedFor(member.userId);
  }

  async function remove(userId: string) {
    setFailure(undefined);
    setAsking(undefined);
    const answer = await removeMember(household.id, userId);
    if (!answer.ok) {
      setFailure(problemMessage(answer.problem));
      return;
    }
    if (userId === me.id) {
      void navigate("/");
    } else {
      setMembers((list) => list?.filter((m) => m.userId !== userId));
    }
  }

  return (
    <section className="card members">
      <h2>Members</h2>
      {members === undefined && failure === undefined && <p>Loading…</p>}
      {members !== undefined && (
        <ul className="member-list">
          {members.map((member) => {
            const isMe = member.userId === me.id;
            const controls = !isMe && mayManage(myRole, member.role);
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
                    value={member.role}
                    onChange={(event) => void changeRole(member, event.target.value as Role)}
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
                    onYes={() => void remove(member.userId)}
                    onNo={() => {
                      cancel("opener");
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
          onYes={() => void remove(me.id)}
          onNo={() => {
            cancel("leave");
          }}
        />
      ) : (
        <button
          ref={leaveButton}
          type="button"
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
