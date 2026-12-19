// Calls for households. Each returns the data, or the Problem the server answered.

import { client, type Problem } from "./client";
import type { components } from "./generated/api";

export type Household = components["schemas"]["Household"];
export type HouseholdSummary = components["schemas"]["HouseholdSummary"];
export type NewHousehold = components["schemas"]["NewHousehold"];
export type Role = components["schemas"]["Role"];

export type Result<T> = { ok: true; data: T } | { ok: false; problem: Problem };

/** Turns an openapi-fetch answer into a Result. An answer without a Problem body gets one. */
function result<T>(answer: { data?: T; error?: unknown; response: Response }): Result<T> {
  if (answer.data !== undefined) {
    return { ok: true, data: answer.data };
  }
  const error = answer.error;
  if (typeof error === "object" && error !== null && "code" in error) {
    return { ok: false, problem: error as Problem };
  }
  const status = answer.response.status;
  return { ok: false, problem: { title: "Unexpected answer", status, code: "unexpected" } };
}

export async function listHouseholds(): Promise<Result<HouseholdSummary[]>> {
  return result(await client.GET("/api/households"));
}

export async function createHousehold(input: NewHousehold): Promise<Result<Household>> {
  return result(await client.POST("/api/households", { body: input }));
}

export async function getHousehold(id: string): Promise<Result<Household>> {
  return result(
    await client.GET("/api/households/{householdId}", { params: { path: { householdId: id } } }),
  );
}

export type HouseholdChanges = components["schemas"]["HouseholdChanges"];

export async function updateHousehold(
  id: string,
  changes: HouseholdChanges,
): Promise<Result<Household>> {
  return result(
    await client.PATCH("/api/households/{householdId}", {
      params: { path: { householdId: id } },
      body: changes,
    }),
  );
}

/** Spec 2.3. Only hides controls: the server checks every change. */
export function mayChangeDetails(role: Role): boolean {
  return role === "ADMIN" || role === "OWNER";
}
