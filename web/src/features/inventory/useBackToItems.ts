import { useEffect, useRef } from "react";
import { useNavigate } from "react-router";

/**
 * Goes to the list, which loads again when it opens. Someone who opened another page before the
 * answer came stays there.
 */
export function useBackToItems(householdId: string): () => void {
  const navigate = useNavigate();
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  return () => {
    if (mounted.current) void navigate(`/households/${householdId}/items`);
  };
}
