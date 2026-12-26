// Calls for the members of a household.

import type { components } from "../../generated/api";
import { client } from "../../shared/client";
import type { Role } from "../../shared/permissions";
import { type Result, send } from "../../shared/result";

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
