// Calls for inviting people to a household, and for the person who was invited.

import type { components } from "../../generated/api";
import { client } from "../../shared/client";
import type { Role } from "../../shared/permissions";
import { type Result, send } from "../../shared/result";

export type PendingInvitation = components["schemas"]["PendingInvitation"];
export type InvitationPreview = components["schemas"]["InvitationPreview"];

export async function listInvitations(householdId: string): Promise<Result<PendingInvitation[]>> {
  return send(
    client.GET("/api/households/{householdId}/invitations", {
      params: { path: { householdId } },
    }),
  );
}

export async function sendInvitation(
  householdId: string,
  email: string,
  role: Role,
): Promise<Result<PendingInvitation>> {
  return send(
    client.POST("/api/households/{householdId}/invitations", {
      params: { path: { householdId } },
      body: { email, role },
    }),
  );
}

export async function revokeInvitation(
  householdId: string,
  invitationId: string,
): Promise<Result<null>> {
  return send(
    client
      .DELETE("/api/households/{householdId}/invitations/{invitationId}", {
        params: { path: { householdId, invitationId } },
      })
      // Success has no body, which would otherwise look like an unexpected answer.
      .then((answer) =>
        answer.response.ok ? { ...answer, data: null } : { ...answer, data: undefined },
      ),
  );
}

export async function previewInvitation(token: string): Promise<Result<InvitationPreview>> {
  return send(client.POST("/api/invitations/preview", { body: { token } }));
}

/** Makes the caller a member of the household. */
export async function acceptInvitation(token: string): Promise<Result<{ householdId: string }>> {
  return send(client.POST("/api/invitations/accept", { body: { token } }));
}
