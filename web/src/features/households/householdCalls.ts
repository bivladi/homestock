// Calls for households. Each returns the data, or the Problem the server answered.

import type { components } from "../../generated/api";
import { client } from "../../shared/client";
import { type Result, send } from "../../shared/result";

export type Household = components["schemas"]["Household"];
export type HouseholdSummary = components["schemas"]["HouseholdSummary"];
export type NewHousehold = components["schemas"]["NewHousehold"];

export async function listHouseholds(): Promise<Result<HouseholdSummary[]>> {
  return send(client.GET("/api/households"));
}

export async function createHousehold(input: NewHousehold): Promise<Result<Household>> {
  return send(client.POST("/api/households", { body: input }));
}

export async function getHousehold(id: string): Promise<Result<Household>> {
  return send(
    client.GET("/api/households/{householdId}", { params: { path: { householdId: id } } }),
  );
}

export type HouseholdChanges = components["schemas"]["HouseholdChanges"];

export async function updateHousehold(
  id: string,
  changes: HouseholdChanges,
): Promise<Result<Household>> {
  return send(
    client.PATCH("/api/households/{householdId}", {
      params: { path: { householdId: id } },
      body: changes,
    }),
  );
}
