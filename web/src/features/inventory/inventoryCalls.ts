// Calls for the items and places of a household.

import type { QueryClient } from "@tanstack/react-query";

import type { components } from "../../generated/api";
import { client } from "../../shared/client";
import { type Result, send } from "../../shared/result";

export type Household = components["schemas"]["Household"];
export type Item = components["schemas"]["Item"];
export type NewItem = components["schemas"]["NewItem"];
export type ItemChanges = components["schemas"]["ItemChanges"];
export type Change = components["schemas"]["Change"];
export type ChangePage = components["schemas"]["ChangePage"];
export type NewChange = components["schemas"]["NewChange"];
export type Place = components["schemas"]["Place"];
export type Entry = components["schemas"]["Entry"];
export type NewEntry = components["schemas"]["NewEntry"];
export type EntryChanges = components["schemas"]["EntryChanges"];

/** The names of what is loaded, for TanStack Query. */
export const loaded = {
  items: (householdId: string) => ["items", householdId],
  item: (householdId: string, itemId: string) => ["item", householdId, itemId],
  places: (householdId: string) => ["places", householdId],
  /** The "to buy" list. */
  entries: (householdId: string) => ["entries", householdId],
  /** All of them, or those of one item. */
  changes: (householdId: string, itemId?: string) =>
    itemId === undefined ? ["changes", householdId] : ["changes", householdId, itemId],
};

/** After something happened to an item or the list: everything that shows items is old. */
export function refreshAfterChange(queryClient: QueryClient, householdId: string) {
  for (const queryKey of [
    loaded.items(householdId),
    ["item", householdId],
    loaded.changes(householdId),
    loaded.entries(householdId),
  ]) {
    void queryClient.invalidateQueries({ queryKey });
  }
}

export async function listItems(householdId: string): Promise<Result<Item[]>> {
  return send(
    client.GET("/api/households/{householdId}/items", { params: { path: { householdId } } }),
  );
}

export async function getItem(householdId: string, itemId: string): Promise<Result<Item>> {
  return send(
    client.GET("/api/households/{householdId}/items/{itemId}", {
      params: { path: { householdId, itemId } },
    }),
  );
}

/** The same key again adds nothing and answers with the item it added. */
export async function addItem(
  householdId: string,
  key: string,
  item: NewItem,
): Promise<Result<Item>> {
  return send(
    client.POST("/api/households/{householdId}/items", {
      params: { path: { householdId }, header: { "Idempotency-Key": key } },
      body: item,
    }),
  );
}

export async function changeItem(
  householdId: string,
  itemId: string,
  changes: ItemChanges,
): Promise<Result<Item>> {
  return send(
    client.PATCH("/api/households/{householdId}/items/{itemId}", {
      params: { path: { householdId, itemId } },
      body: changes,
    }),
  );
}

export async function removeItem(householdId: string, itemId: string): Promise<Result<null>> {
  return send(
    client
      .DELETE("/api/households/{householdId}/items/{itemId}", {
        params: { path: { householdId, itemId } },
      })
      .then(withoutBody),
  );
}

/** Newest first. The next page starts before the last change of the one before. */
export async function listChanges(
  householdId: string,
  itemId?: string,
  before?: string,
): Promise<Result<ChangePage>> {
  const query = {
    ...(itemId === undefined ? {} : { itemId }),
    ...(before === undefined ? {} : { before }),
  };
  return send(
    client.GET("/api/households/{householdId}/changes", {
      params: { path: { householdId }, query },
    }),
  );
}

/** The same key again changes nothing and answers with the first change. */
export async function addChange(
  householdId: string,
  key: string,
  change: NewChange,
): Promise<Result<Change>> {
  return send(
    client.POST("/api/households/{householdId}/changes", {
      params: { path: { householdId }, header: { "Idempotency-Key": key } },
      body: change,
    }),
  );
}

export async function listEntries(householdId: string): Promise<Result<Entry[]>> {
  return send(
    client.GET("/api/households/{householdId}/shopping-list/entries", {
      params: { path: { householdId } },
    }),
  );
}

/** The same key again adds nothing and answers with the entry it added. */
export async function addEntry(
  householdId: string,
  key: string,
  entry: NewEntry,
): Promise<Result<Entry>> {
  return send(
    client.POST("/api/households/{householdId}/shopping-list/entries", {
      params: { path: { householdId }, header: { "Idempotency-Key": key } },
      body: entry,
    }),
  );
}

export async function changeEntry(
  householdId: string,
  entryId: string,
  changes: EntryChanges,
): Promise<Result<Entry>> {
  return send(
    client.PATCH("/api/households/{householdId}/shopping-list/entries/{entryId}", {
      params: { path: { householdId, entryId } },
      body: changes,
    }),
  );
}

export async function removeEntry(householdId: string, entryId: string): Promise<Result<null>> {
  return send(
    client
      .DELETE("/api/households/{householdId}/shopping-list/entries/{entryId}", {
        params: { path: { householdId, entryId } },
      })
      .then(withoutBody),
  );
}

export async function listPlaces(householdId: string): Promise<Result<Place[]>> {
  return send(
    client.GET("/api/households/{householdId}/places", { params: { path: { householdId } } }),
  );
}

/** The same key again adds nothing and answers with the place it added. */
export async function addPlace(
  householdId: string,
  key: string,
  name: string,
): Promise<Result<Place>> {
  return send(
    client.POST("/api/households/{householdId}/places", {
      params: { path: { householdId }, header: { "Idempotency-Key": key } },
      body: { name },
    }),
  );
}

export async function renamePlace(
  householdId: string,
  place: Place,
  name: string,
): Promise<Result<Place>> {
  return send(
    client.PATCH("/api/households/{householdId}/places/{placeId}", {
      params: { path: { householdId, placeId: place.id } },
      body: { version: place.version, name },
    }),
  );
}

export async function removePlace(householdId: string, placeId: string): Promise<Result<null>> {
  return send(
    client
      .DELETE("/api/households/{householdId}/places/{placeId}", {
        params: { path: { householdId, placeId } },
      })
      .then(withoutBody),
  );
}

/** Success has no body, which would otherwise look like an unexpected answer. */
function withoutBody(answer: { error?: unknown; response: Response }) {
  return { ...answer, data: answer.response.ok ? null : undefined };
}
