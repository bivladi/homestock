import { useQueryClient } from "@tanstack/react-query";
import { useRef } from "react";

import type { Problem } from "../../shared/client";
import { problemMessage } from "../../shared/problems";
import type { Result } from "../../shared/result";
import {
  changeEntry,
  type Entry,
  type EntryChanges,
  loaded,
  refreshAfterChange,
} from "./inventoryCalls";
import { showEntries } from "./useEntries";

/** Orders, buys, lets arrive or puts back what is on the list. */
export function useEntryPatch(householdId: string) {
  const queryClient = useQueryClient();
  const running = useRef(new Set<string>());

  return {
    /**
     * Answers with nothing when this entry is being changed already. The list shows a success at
     * once. Call refresh after the last change.
     */
    patch: async (
      entry: Entry,
      changes: Omit<EntryChanges, "version">,
    ): Promise<Result<Entry> | undefined> => {
      if (running.current.has(entry.id)) return undefined;
      running.current.add(entry.id);
      const answer = await changeEntry(householdId, entry.id, {
        version: entry.version,
        ...changes,
      });
      if (answer.ok) {
        const now = answer.data;
        await showEntries(queryClient, householdId, (entries) =>
          now.status === "DONE"
            ? entries.filter(({ id }) => id !== now.id)
            : entries.map((other) => (other.id === now.id ? now : other)),
        );
      }
      running.current.delete(entry.id);
      return answer;
    },

    /** Loads what a change may have changed, and answers with the list as it is then. */
    refresh: async (): Promise<Entry[] | undefined> => {
      const queryKey = loaded.entries(householdId);
      refreshAfterChange(queryClient, householdId);
      // Waits for the list that is loading now, instead of asking for it twice.
      await queryClient.refetchQueries({ queryKey, type: "active" }, { cancelRefetch: false });
      return queryClient.getQueryData<Entry[]>(queryKey);
    },
  };
}

/**
 * The words for a change that was refused.
 *
 * @param entry as the person saw it
 * @param now the list as it is after that
 */
export function refusal(problem: Problem, entry: Entry, now: Entry[] | undefined): string {
  if (problem.code === "invalid-entry" && problem.detail !== undefined) return problem.detail;
  if (problem.code === "version-conflict" && now !== undefined) {
    const current = now.find(({ id }) => id === entry.id);
    if (current === undefined) return problemMessage({ ...problem, code: "entry-not-found" });
    if (entry.status === "TO_BUY" && current.status === "ORDERED") {
      return `${current.orderedBy ?? "Someone"} has already ordered this.`;
    }
  }
  return problemMessage(problem);
}
