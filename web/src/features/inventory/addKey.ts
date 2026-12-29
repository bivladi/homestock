import { useRef } from "react";

/**
 * Keys for adding things. Sending the same contents again, after an answer got lost, uses the same
 * key, so nothing is added twice. Other contents get a new key, or the server would answer with
 * what it added the first time. After a success, call forget: the next one is a new thing even if
 * it looks the same.
 */
export function useAddKey() {
  const last = useRef<{ contents: string; key: string }>(undefined);
  return {
    keyFor(contents: unknown): string {
      const text = JSON.stringify(contents);
      if (last.current?.contents !== text) {
        last.current = { contents: text, key: crypto.randomUUID() };
      }
      return last.current.key;
    },
    forget() {
      last.current = undefined;
    },
  };
}
