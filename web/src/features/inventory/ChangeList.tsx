import { useInfiniteQuery } from "@tanstack/react-query";
import { useEffect, useRef } from "react";
import { Link } from "react-router";

import { mayChangeAmounts } from "../../shared/permissions";
import { failureMessage, unwrap } from "../../shared/queries";
import { changeText } from "./changeText";
import { type Change, type Household, listChanges, loaded } from "./inventoryCalls";

const time = new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" });

/** What happened, newest first: to one item, or to all of them with links to each. */
export function ChangeList({
  household,
  itemId,
  onUndo,
}: {
  household: Household;
  itemId?: string;
  onUndo: (change: Change) => void;
}) {
  const { data, error, hasNextPage, isFetchingNextPage, fetchNextPage } = useInfiniteQuery({
    queryKey: loaded.changes(household.id, itemId),
    queryFn: async ({ pageParam }) => unwrap(await listChanges(household.id, itemId, pageParam)),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: ({ changes, more }) => (more ? changes.at(-1)?.id : undefined),
  });
  const changes = data?.pages.flatMap((page) => page.changes);

  return (
    <>
      {changes === undefined && error === null && <p>Loading…</p>}
      {changes?.length === 0 && <p>Nothing has happened yet.</p>}
      {changes !== undefined && changes.length > 0 && (
        <ul className="list">
          {changes.map((change) => (
            <ChangeRow
              key={change.id}
              household={household}
              change={change}
              withLink={itemId === undefined}
              onUndo={onUndo}
            />
          ))}
        </ul>
      )}
      {error !== null && <p role="alert">{failureMessage(error)}</p>}
      {hasNextPage && (
        <button
          type="button"
          onClick={() => {
            if (!isFetchingNextPage) void fetchNextPage();
          }}
        >
          Show older
        </button>
      )}
    </>
  );
}

function ChangeRow({
  household,
  change,
  withLink,
  onUndo,
}: {
  household: Household;
  change: Change;
  withLink: boolean;
  onUndo: (change: Change) => void;
}) {
  const row = useRef<HTMLLIElement>(null);
  const clicked = useRef(false);
  const text = changeText(change);

  useEffect(() => {
    // The button goes away with the undo, and the focus with it. The change itself stays.
    if (clicked.current && change.undone && document.activeElement === document.body) {
      row.current?.focus();
    }
  }, [change.undone]);

  return (
    <li ref={row} tabIndex={-1} className="row">
      <div className="change">
        {withLink && !change.itemRemoved ? (
          <Link to={`/households/${household.id}/items/${change.itemId}`}>{text}</Link>
        ) : (
          text
        )}
        <span className="where">
          <time dateTime={change.at}>{time.format(new Date(change.at))}</time>
          {change.undone && " · undone"}
        </span>
      </div>
      {change.undoable && mayChangeAmounts(household.role) && (
        <button
          type="button"
          aria-label={`Undo: ${text}`}
          onClick={() => {
            clicked.current = true;
            onUndo(change);
          }}
        >
          Undo
        </button>
      )}
    </li>
  );
}
