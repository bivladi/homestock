import { useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef } from "react";
import { useNavigate } from "react-router";

import { loaded } from "./inventoryCalls";

/**
 * For after a change that worked: goes to the list. Someone who opened another page before the
 * answer came stays there, but what that page shows is old now, so it loads again.
 */
export function useBackToItems(householdId: string): () => Promise<void> {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  return async () => {
    if (mounted.current) void navigate(`/households/${householdId}/items`);
    for (const queryKey of [loaded.items(householdId), loaded.places(householdId)]) {
      // A list that was asked for before the change must not count as new.
      await queryClient.cancelQueries({ queryKey });
      void queryClient.invalidateQueries({ queryKey });
    }
  };
}
