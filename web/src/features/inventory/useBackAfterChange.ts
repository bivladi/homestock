import { useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef } from "react";
import { useNavigate } from "react-router";

import { loaded, refreshAfterChange } from "./inventoryCalls";

/**
 * For after a change that worked: goes to another page. Someone who opened another page before the
 * answer came stays there, but what that page shows is old now, so it loads again.
 */
export function useBackAfterChange(householdId: string, to: string): () => Promise<void> {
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
    if (mounted.current) void navigate(to);
    const lists = [
      loaded.items(householdId),
      loaded.places(householdId),
      loaded.changes(householdId),
      loaded.entries(householdId),
    ];
    // What was asked for before the change must not count as new.
    await Promise.all(lists.map((queryKey) => queryClient.cancelQueries({ queryKey })));
    refreshAfterChange(queryClient, householdId);
    void queryClient.invalidateQueries({ queryKey: loaded.places(householdId) });
  };
}
