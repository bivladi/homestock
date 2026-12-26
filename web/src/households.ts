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

/** Waits for the answer. A request that got none, for example offline, is a Problem too. */
async function send<T>(
  request: Promise<{ data?: T; error?: unknown; response: Response }>,
): Promise<Result<T>> {
  try {
    return result(await request);
  } catch {
    return { ok: false, problem: { title: "No answer", status: 0, code: "unreachable" } };
  }
}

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

/** Spec 2.3. Only hides controls: the server checks every change. */
export function mayChangeDetails(role: Role): boolean {
  return role === "ADMIN" || role === "OWNER";
}

export type Member = components["schemas"]["Member"];

export async function listMembers(householdId: string): Promise<Result<Member[]>> {
  return send(
    client.GET("/api/households/{householdId}/members", {
      params: { path: { householdId } },
    }),
  );
}

export async function changeMemberRole(
  householdId: string,
  userId: string,
  role: Role,
): Promise<Result<Member>> {
  return send(
    client.PATCH("/api/households/{householdId}/members/{userId}", {
      params: { path: { householdId, userId } },
      body: { role },
    }),
  );
}

/** Removes a member; with the caller's own id, leaves the household. */
export async function removeMember(householdId: string, userId: string): Promise<Result<null>> {
  return send(
    client
      .DELETE("/api/households/{householdId}/members/{userId}", {
        params: { path: { householdId, userId } },
      })
      // Success has no body, which would otherwise look like an unexpected answer.
      .then((answer) =>
        answer.response.ok ? { ...answer, data: null } : { ...answer, data: undefined },
      ),
  );
}

const ROLES: Role[] = ["OWNER", "ADMIN", "MEMBER", "VIEWER"];

/** Spec 2.3: who may change the role of, or remove, whom. Only hides controls. */
export function mayManage(actor: Role, target: Role): boolean {
  return actor === "OWNER" || (actor === "ADMIN" && (target === "MEMBER" || target === "VIEWER"));
}

/** The roles the actor may give, most rights first. */
export function assignableRoles(actor: Role): Role[] {
  return ROLES.filter((role) => mayManage(actor, role));
}
