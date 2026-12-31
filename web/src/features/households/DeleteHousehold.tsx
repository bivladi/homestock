import { useQueryClient } from "@tanstack/react-query";
import { type SyntheticEvent, useEffect, useId, useRef, useState } from "react";
import { useNavigate } from "react-router";

import { problemMessage } from "../../shared/problems";
import { useRefocus } from "../../shared/useRefocus";
import { listMembers } from "../members/memberCalls";
import { deleteHousehold, type Household } from "./householdCalls";
import { deletedState } from "./useDeleted";

/** As a person reads it: several spaces look like one, and a phone adds one at the end. */
function readable(name: string): string {
  return name.normalize("NFC").replace(/\s+/gu, " ").trim();
}

/** Deletes the household for everyone, after its name was typed. */
export function DeleteHousehold({ household }: { household: Household }) {
  const [asking, setAsking] = useState(false);
  const button = useRef<HTMLButtonElement>(null);
  const wasAsking = useRef(false);

  useEffect(() => {
    if (wasAsking.current && !asking) button.current?.focus();
    wasAsking.current = asking;
  }, [asking]);

  return (
    <section className="card">
      <h2>Delete this household</h2>
      {asking ? (
        <TypeTheName
          household={household}
          onCancel={() => {
            setAsking(false);
          }}
        />
      ) : (
        <button
          ref={button}
          type="button"
          onClick={() => {
            setAsking(true);
          }}
        >
          Delete…
        </button>
      )}
    </section>
  );
}

function TypeTheName({ household, onCancel }: { household: Household; onCancel: () => void }) {
  const id = useId();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [typed, setTyped] = useState("");
  const [members, setMembers] = useState<number>();
  const [isWrong, setIsWrong] = useState(false);
  const [failure, setFailure] = useState<string>();
  const [sending, setSending] = useState(false);
  const form = useRef<HTMLFormElement>(null);
  const field = useRef<HTMLInputElement>(null);
  const focus = useRefocus(form);
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    field.current?.focus();
    // Only for the words below, which are true without it too.
    void listMembers(household.id).then((answer) => {
      if (mounted.current && answer.ok) setMembers(answer.data.length);
    });
    return () => {
      mounted.current = false;
    };
  }, [household.id]);

  async function submit(event: SyntheticEvent) {
    event.preventDefault();
    focus.submitted();
    setFailure(undefined);
    const wrong = readable(typed) !== readable(household.name);
    setIsWrong(wrong);
    if (wrong) {
      focus.refused();
      return;
    }
    setSending(true);
    const answer = await deleteHousehold(household.id);
    // Not found: an earlier try worked, and only its answer was lost.
    if (answer.ok || answer.problem.code === "household-not-found") {
      if (mounted.current) {
        void navigate("/", { replace: true, state: deletedState(household) });
      } else {
        // Someone who opened another page meanwhile stays there. It loads again and says so.
        void queryClient.invalidateQueries({
          predicate: ({ queryKey }) =>
            queryKey[0] === "households" || queryKey.includes(household.id),
        });
      }
      return;
    }
    setSending(false);
    setFailure(problemMessage(answer.problem));
    focus.refused();
  }

  const whose =
    members === undefined
      ? " for all its members,"
      : members > 1
        ? ` for all ${String(members)} members,`
        : "";

  return (
    <form ref={form} onSubmit={(event) => void submit(event)} noValidate>
      <p className="wraps" id={`${id}-lost`}>
        {`This deletes “${household.name}”${whose} with its items, list and activity. It cannot be undone.`}
      </p>
      <label htmlFor={`${id}-name`}>Type the name of the household to confirm</label>
      <input
        ref={field}
        id={`${id}-name`}
        value={typed}
        autoComplete="off"
        aria-invalid={isWrong}
        aria-describedby={`${id}-${isWrong ? "wrong" : "lost"}`}
        onChange={(event) => {
          setTyped(event.target.value);
        }}
      />
      {isWrong && (
        <p className="field-error" id={`${id}-wrong`}>
          This is not the name of the household.
        </p>
      )}
      {failure !== undefined && <p role="alert">{failure}</p>}
      <button type="submit" disabled={sending}>
        Delete for good
      </button>
      <button type="button" className="quiet" disabled={sending} onClick={onCancel}>
        Cancel
      </button>
    </form>
  );
}
