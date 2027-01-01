// Who may do what in a household, as in Permissions in the backend.

import type { components } from "../generated/api";

export type Role = components["schemas"]["Role"];

/** Spec 2.3. Only hides controls: the server checks every change. */
export function mayChangeDetails(role: Role): boolean {
  return role === "ADMIN" || role === "OWNER";
}

/** Spec 2.3: who sees, sends and revokes invitations. Which roles: see assignableRoles. */
export function mayManageInvitations(role: Role): boolean {
  return role === "ADMIN" || role === "OWNER";
}

/** Phase 1, spec 2.6: who adds, changes and removes items and places. */
export function mayChangeItems(role: Role): boolean {
  return role !== "VIEWER";
}

/** Phase 1, spec 2.6: who uses items, corrects amounts and undoes changes. */
export function mayChangeAmounts(role: Role): boolean {
  return role !== "VIEWER";
}

/** Phase 1, spec 2.7. */
export function mayDeleteHousehold(role: Role): boolean {
  return role === "OWNER";
}

const ROLES: Role[] = ["OWNER", "ADMIN", "MEMBER", "VIEWER"];

/** Most rights first. */
export function compareRoles(a: Role, b: Role): number {
  return ROLES.indexOf(a) - ROLES.indexOf(b);
}

/** Spec 2.3: who may change the role of, or remove, whom. Only hides controls. */
export function mayManage(actor: Role, target: Role): boolean {
  return actor === "OWNER" || (actor === "ADMIN" && (target === "MEMBER" || target === "VIEWER"));
}

/** The roles the actor may give, most rights first. */
export function assignableRoles(actor: Role): Role[] {
  return ROLES.filter((role) => mayManage(actor, role));
}
