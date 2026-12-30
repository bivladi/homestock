import { useQueryClient } from "@tanstack/react-query";

import type { Problem } from "../../shared/client";
import {
  changeItem,
  type Item,
  type ItemChanges,
  loaded,
  refreshAfterChange,
} from "./inventoryCalls";

/**
 * Changes an item on its own page. Answers with the Problem, or nothing when it worked. Either way
 * the page then shows the item as it is now, so trying again starts from its latest version.
 */
export function useItemPatch(householdId: string, item: Item) {
  const queryClient = useQueryClient();
  return async (changes: Omit<ItemChanges, "version">): Promise<Problem | undefined> => {
    const answer = await changeItem(householdId, item.id, { version: item.version, ...changes });
    const queryKey = loaded.item(householdId, item.id);
    if (!answer.ok) {
      await queryClient.invalidateQueries({ queryKey });
      refreshAfterChange(queryClient, householdId);
      return answer.problem;
    }
    // An answer from before the change must not replace this one.
    await queryClient.cancelQueries({ queryKey });
    queryClient.setQueryData<Item>(queryKey, answer.data);
    refreshAfterChange(queryClient, householdId);
    return undefined;
  };
}
