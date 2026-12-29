import { useEffect, useId, useRef } from "react";

/** A question before something that cannot be undone. */
export function Confirm({
  question,
  yes,
  onYes,
  onNo,
}: {
  question: string;
  yes: string;
  onYes: () => void;
  onNo: () => void;
}) {
  const questionId = useId();
  const cancelButton = useRef<HTMLButtonElement>(null);

  // Keyboard and screen reader users land on the question, on its safe answer.
  useEffect(() => {
    cancelButton.current?.focus();
  }, []);

  return (
    <div className="confirm" role="group" aria-labelledby={questionId}>
      <p id={questionId}>{question}</p>
      <button type="button" onClick={onYes}>
        {yes}
      </button>
      <button ref={cancelButton} type="button" className="quiet" onClick={onNo}>
        Cancel
      </button>
    </div>
  );
}
