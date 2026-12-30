import { type QueryClient, useQuery, useQueryClient } from "@tanstack/react-query";

import type { Result } from "../../shared/result";
import { unwrap } from "../../shared/queries";
import { useAddKey } from "./addKey";
import {
  addEntry,
  type Entry,
  listEntries,
  loaded,
  type NewEntry,
  refreshAfterChange,
} from "./inventoryCalls";

/** What is to buy and on its way. */
export function useEntries(householdId: string) {
  return useQuery({
    queryKey: loaded.entries(householdId),
    queryFn: async () => unwrap(await listEntries(householdId)),
  });
}

/** Shows the answer to a change at once, then loads everything it may have changed. */
export async function showEntries(
  queryClient: QueryClient,
  householdId: string,
  change: (entries: Entry[]) => Entry[],
) {
  const queryKey = loaded.entries(householdId);
  // What was asked for before the change must not bring the old list back.
  await queryClient.cancelQueries({ queryKey });
  queryClient.setQueryData<Entry[]>(queryKey, (entries) => entries && change(entries));
}

/** Puts something on the list. Sending the same again after a lost answer adds it once. */
export function useNewEntry(householdId: string) {
  const queryClient = useQueryClient();
  const keys = useAddKey();
  return async (entry: NewEntry): Promise<Result<Entry>> => {
    const answer = await addEntry(householdId, keys.keyFor(entry), entry);
    if (answer.ok) {
      keys.forget();
      const added = answer.data;
      await showEntries(queryClient, householdId, (entries) =>
        added.status === "DONE" || entries.some(({ id }) => id === added.id)
          ? entries
          : [...entries, added],
      );
    }
    refreshAfterChange(queryClient, householdId);
    return answer.ok || answer.problem.code !== "unreachable"
      ? answer
      : { ok: false, problem: { ...answer.problem, code: "unreachable-try-again" } };
  };
}
