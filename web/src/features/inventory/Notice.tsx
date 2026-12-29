import { useEffect, useRef } from "react";

import type { Change } from "./inventoryCalls";
import type { TapNotice } from "./useTap";

/**
 * What the last tap did, at the bottom of the screen. Always on the page, because a screen reader
 * announces only what changes inside something it knows.
 */
export function Notice({
  notice,
  onUndo,
}: {
  notice: TapNotice | undefined;
  /** Left out where "Undo" stands next to each change anyway. */
  onUndo?: (change: Change) => void;
}) {
  const box = useRef<HTMLDivElement>(null);
  const had = useRef(false);

  useEffect(() => {
    // The button "Undo" goes away after it was used, and the focus with it.
    if (had.current && document.activeElement === document.body) box.current?.focus();
    had.current = notice !== undefined;
  }, [notice]);

  const undo = notice?.undo;
  return (
    <div ref={box} tabIndex={-1} className={notice === undefined ? undefined : "notice"}>
      <span role="status">{notice?.failed === false && notice.text}</span>
      {notice?.failed === true && <span role="alert">{notice.text}</span>}
      {undo !== undefined && onUndo !== undefined && (
        <button
          type="button"
          onClick={() => {
            onUndo(undo);
          }}
        >
          Undo
        </button>
      )}
    </div>
  );
}
