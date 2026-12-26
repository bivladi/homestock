import { useNavigate } from "react-router";

import { browserTimezone, HouseholdForm } from "./HouseholdForm";
import { createHousehold } from "./householdCalls";

export function CreateHousehold({ heading = "New household" }: { heading?: string }) {
  const navigate = useNavigate();

  return (
    <HouseholdForm
      heading={heading}
      initial={{ name: "", timezone: browserTimezone, currency: "EUR" }}
      submitLabel="Create"
      onSubmit={async (details) => {
        const answer = await createHousehold(details);
        if (!answer.ok) {
          return answer.problem;
        }
        void navigate(`/households/${answer.data.id}`);
        return undefined;
      }}
    />
  );
}
