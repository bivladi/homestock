import { type RefObject, useEffect, useRef, useState } from "react";

/**
 * Where the keyboard goes when a form is refused: to the first field that is wrong, so that a
 * screen reader reads its message, or else back to the submit button. Turning that button off
 * while the server decides loses the focus. Someone who moved on meanwhile stays there.
 */
export function useRefocus(form: RefObject<HTMLFormElement | null>) {
  const from = useRef<Element>(null);
  const [refusals, setRefusals] = useState(0);

  // After the render, when the fields are marked and the button is back.
  useEffect(() => {
    if (refusals === 0) return;
    const lost = document.activeElement === document.body;
    if (!lost && document.activeElement !== from.current) return;
    const wrong = form.current?.querySelector<HTMLElement>('[aria-invalid="true"]');
    if (wrong) wrong.focus();
    else if (lost) form.current?.querySelector<HTMLElement>('[type="submit"]')?.focus();
  }, [refusals, form]);

  return {
    submitted: () => {
      from.current = document.activeElement;
    },
    refused: () => {
      setRefusals((count) => count + 1);
    },
  };
}
