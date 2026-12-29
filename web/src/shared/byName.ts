// The database sorts by code, so "Öl" would come after "Zucker". The browser knows the language.
const collator = new Intl.Collator();

/** Compares names as people sort them. */
export function compareNames(a: string, b: string): number {
  return collator.compare(a, b);
}

/** The same things in the order of their names. */
export function byName<T extends { name: string }>(all: T[]): T[] {
  return all.toSorted((a, b) => compareNames(a.name, b.name));
}
