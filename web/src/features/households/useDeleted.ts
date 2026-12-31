import { useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router";

type Deleted = { id: string; name: string };

/** What the page of a deleted household hands to the home page. */
export function deletedState({ id, name }: Deleted): { deleted: Deleted } {
  return { deleted: { id, name } };
}

/** On the home page: the name of the household that was just deleted, if there is one. */
export function useDeleted(): string | undefined {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const state = useLocation().state as { deleted?: Deleted } | null;
  const [deleted] = useState(state?.deleted);

  useEffect(() => {
    if (deleted === undefined) return;
    // Here and not on its own page, which would load everything again while it is still open.
    queryClient.removeQueries({ predicate: ({ queryKey }) => queryKey.includes(deleted.id) });
    // The browser keeps the state of a page, so a reload would say it again.
    void navigate(".", { replace: true, state: null });
  }, [deleted, navigate, queryClient]);

  return deleted?.name;
}
