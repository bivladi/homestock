// Helpers for tests: a fake BFF that answers by method and path.

import { vi } from "vitest";

export type Answers = Record<string, Response | (() => Response | Promise<Response>)>;

/** Replaces fetch. Keys are "GET /api/households"; anything else gets 404. */
export function fakeBff(answers: Answers) {
  const fetchMock = vi.fn<typeof fetch>((input, init) => {
    const request =
      input instanceof Request
        ? input
        : new Request(new URL(String(input), "http://localhost"), init);
    const key = `${request.method} ${new URL(request.url).pathname}`;
    const answer = answers[key];
    if (answer === undefined) {
      return Promise.resolve(new Response(null, { status: 404 }));
    }
    return Promise.resolve(typeof answer === "function" ? answer() : answer.clone());
  });
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

/** The requests the fake BFF received, as "METHOD /path". */
export async function sentBodies(
  fetchMock: ReturnType<typeof fakeBff>,
  key: string,
): Promise<unknown[]> {
  const bodies: unknown[] = [];
  for (const [input] of fetchMock.mock.calls) {
    if (input instanceof Request && `${input.method} ${new URL(input.url).pathname}` === key) {
      bodies.push(await input.clone().json());
    }
  }
  return bodies;
}

export function problem(status: number, code: string, detail: string, field?: string): Response {
  return Response.json(
    { title: "Problem", status, code, detail, ...(field === undefined ? {} : { field }) },
    { status, headers: { "Content-Type": "application/problem+json" } },
  );
}

export const anna = {
  id: "u1",
  name: "Anna Adams",
  email: "anna@example.com",
  client: "homestock-bff",
};

export const apartment = {
  id: "0196f000-0000-7000-8000-000000000001",
  name: "Apartment",
  timezone: "Europe/Berlin",
  currency: "EUR",
  version: 0,
  role: "OWNER",
};

/** An answer the test sends when it calls release(), to see what the page shows meanwhile. */
export function later(response: Response) {
  let release = () => {};
  const answer = () =>
    new Promise<Response>((resolve) => {
      release = () => {
        resolve(response);
      };
    });
  return {
    answer,
    release: () => {
      release();
    },
  };
}

/** What fetch does when the server cannot be reached. */
export function offline(): Promise<Response> {
  return Promise.reject(new TypeError("Failed to fetch"));
}

/** The members of apartment as the server sends them; Anna is the caller. */
export function membersWith(annaRole: string, ...others: { name: string; role: string }[]) {
  return [
    { userId: anna.id, name: anna.name, role: annaRole, joinedAt: "2026-12-01T09:00:00Z" },
    ...others.map((other, index) => ({
      userId: `u${String(index + 2)}`,
      name: other.name,
      role: other.role,
      joinedAt: "2026-12-01T10:00:00Z",
    })),
  ];
}

/** The requests the fake BFF received with a header of this name, in order. */
export function sentHeaders(
  fetchMock: ReturnType<typeof fakeBff>,
  key: string,
  header: string,
): (string | null)[] {
  return fetchMock.mock.calls.flatMap(([input]) =>
    input instanceof Request && `${input.method} ${new URL(input.url).pathname}` === key
      ? [input.headers.get(header)]
      : [],
  );
}

/** Answers with one response after the other. The last one stays. */
export function inTurn(...answers: (Response | (() => Promise<Response>))[]) {
  let next = 0;
  return () => {
    const answer = answers[Math.min(next++, answers.length - 1)];
    if (answer === undefined) throw new Error("inTurn needs an answer");
    return typeof answer === "function" ? answer() : answer.clone();
  };
}

export const bathroom = { id: "p1", name: "Bathroom", itemCount: 1, version: 0 };
export const kitchen = { id: "p2", name: "Kitchen", itemCount: 2, version: 0 };

export const paper = {
  id: "i1",
  name: "Toilet paper",
  unit: "rolls",
  amount: 8,
  minimum: 2,
  low: false,
  runningLow: false,
  placeIds: [bathroom.id],
  version: 0,
};
export const soap = {
  id: "i2",
  name: "Dish soap",
  amount: 1,
  minimum: 2,
  low: true,
  runningLow: false,
  placeIds: [kitchen.id],
  version: 0,
};
export const oatMilk = {
  id: "i3",
  name: "Oat Milk",
  minimum: 2,
  low: false,
  runningLow: false,
  placeIds: [kitchen.id],
  version: 0,
};

/** Anna used one of paper, and 7 are left. */
export const usedPaper = {
  id: "c1",
  type: "USED",
  itemId: paper.id,
  itemName: paper.name,
  itemRemoved: false,
  userName: anna.name,
  at: "2026-12-29T10:00:00Z",
  amountDifference: -1,
  amountAfter: 7,
  undone: false,
  undoable: true,
};
export const undonePaper = {
  ...usedPaper,
  id: "c2",
  type: "UNDO",
  amountDifference: 1,
  amountAfter: 8,
  undoes: usedPaper.id,
  undoable: false,
};

/** Paper is on the list because only 1 is left. */
export const paperToBuy = {
  id: "e1",
  status: "TO_BUY",
  name: paper.name,
  itemId: paper.id,
  unit: paper.unit,
  amount: 1,
  minimum: 2,
  low: true,
  suggestedQuantity: 1,
  removable: false,
  version: 0,
};
export const paperOrdered = {
  ...paperToBuy,
  status: "ORDERED",
  quantity: 8,
  suggestedQuantity: 8,
  orderedBy: anna.name,
  orderedAt: "2026-12-29T10:00:00Z",
  version: 1,
};
export const paperArrived = {
  ...paperOrdered,
  status: "DONE",
  amount: 9,
  low: false,
  changeId: "c8",
  version: 2,
};
export const oilToBuy = {
  id: "e2",
  status: "TO_BUY",
  name: "Olive oil",
  itemId: "i4",
  minimum: 2,
  low: true,
  removable: false,
  version: 0,
};
export const candles = {
  id: "e3",
  status: "TO_BUY",
  name: "Birthday candles",
  low: false,
  addedBy: "Ben Brown",
  removable: true,
  version: 0,
};
