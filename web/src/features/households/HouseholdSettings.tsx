import { useState } from "react";

import type { Me } from "../../shared/api";
import { mayChangeDetails, mayDeleteHousehold } from "../../shared/permissions";
import { Invitations } from "../invitations/Invitations";
import { Members } from "../members/Members";
import { DeleteHousehold } from "./DeleteHousehold";
import { type Household, type HouseholdChanges, updateHousehold } from "./householdCalls";
import { HouseholdForm } from "./HouseholdForm";

/** The tab "Settings": details, members, invitations and deleting. */
export function HouseholdSettings({
  household,
  me,
  onChanged,
}: {
  household: Household;
  me: Me;
  onChanged: (household: Household) => void;
}) {
  const [saved, setSaved] = useState(false);

  return (
    <>
      <section className="card">
        <p>Your role: {household.role}</p>
        <dl className="details">
          <dt>Timezone</dt>
          <dd>{household.timezone}</dd>
          <dt>Currency</dt>
          <dd>{household.currency}</dd>
        </dl>
        {saved && <p role="status">Saved.</p>}
      </section>
      {mayChangeDetails(household.role) && (
        <HouseholdForm
          // A new version starts the form again from what the server holds.
          key={household.version}
          heading="Settings"
          initial={household}
          submitLabel="Save"
          onSubmit={async (details) => {
            setSaved(false);
            const changes: HouseholdChanges = { version: household.version };
            if (details.name !== household.name) changes.name = details.name;
            if (details.timezone !== household.timezone) changes.timezone = details.timezone;
            if (details.currency !== household.currency) changes.currency = details.currency;
            const answer = await updateHousehold(household.id, changes);
            if (!answer.ok) return answer.problem;
            setSaved(true);
            onChanged(answer.data);
            return undefined;
          }}
        />
      )}
      <Members household={household} me={me} />
      <Invitations household={household} />
      {mayDeleteHousehold(household.role) && <DeleteHousehold household={household} />}
    </>
  );
}
