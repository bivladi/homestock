import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState } from "react";

import { byName } from "../../shared/byName";
import type { Problem } from "../../shared/client";
import { problemMessage } from "../../shared/problems";
import { unwrap } from "../../shared/queries";
import { useAddKey } from "./addKey";
import { addPlace, listPlaces, loaded, type Place } from "./inventoryCalls";

export function usePlaces(householdId: string) {
  return useQuery({
    queryKey: loaded.places(householdId),
    queryFn: async () => unwrap(await listPlaces(householdId)),
    select: byName<Place>,
  });
}

/** What a person sees next to the name of a place. */
export function placeProblem(problem: Problem): string {
  return problem.code === "invalid-place" && problem.detail !== undefined
    ? problem.detail
    : problemMessage(problem);
}

/** The field for a new place, and adding it. */
export function useNewPlace(householdId: string) {
  const queryClient = useQueryClient();
  const keys = useAddKey();
  const [name, setName] = useState("");
  const [error, setError] = useState<string>();
  const running = useRef<{ wanted: string; result: Promise<Place | undefined> }>(undefined);

  /**
   * Answers with the place, or nothing when it was refused or there is nothing to add. While the
   * same name is being added, waits for that answer.
   */
  function add(): Promise<Place | undefined> {
    const wanted = name.trim();
    if (wanted === "") return Promise.resolve(undefined);
    if (running.current?.wanted === wanted) return running.current.result;
    const mine = {
      wanted,
      result: send(wanted).finally(() => {
        if (running.current === mine) running.current = undefined;
      }),
    };
    running.current = mine;
    return mine.result;
  }

  async function send(wanted: string): Promise<Place | undefined> {
    setError(undefined);
    const answer = await addPlace(householdId, keys.keyFor(wanted), wanted);
    if (!answer.ok) {
      setError(
        placeProblem(
          answer.problem.code === "unreachable"
            ? { ...answer.problem, code: "unreachable-try-again" }
            : answer.problem,
        ),
      );
      return undefined;
    }
    keys.forget();
    // What the person typed meanwhile stays.
    setName((now) => (now.trim() === wanted ? "" : now));
    // Shown at once. A list that was asked for before the place existed must not replace it.
    const queryKey = loaded.places(householdId);
    await queryClient.cancelQueries({ queryKey });
    queryClient.setQueryData<Place[]>(queryKey, (places) => places && [...places, answer.data]);
    void queryClient.invalidateQueries({ queryKey });
    return answer.data;
  }

  return { name, setName, error, add };
}
