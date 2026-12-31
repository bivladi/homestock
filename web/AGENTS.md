# Web: rules for coding agents

The React app. It talks only to the BFF, which holds the tokens. To add or change an API operation, use the `add-endpoint` skill.

## Structure

```text
src
├── main.tsx              starts the app
├── app                   App with the routes, Layout, styles.css
├── features
│   ├── households        the list and the form, and the page of a household with its tabs
│   ├── inventory         the tabs "To buy", "Items" and "Activity"
│   ├── members           the members section of the tab "Settings"
│   └── invitations       the invitations section of that tab, and the page of a link
├── shared                what several features need: the client, results, queries, permissions, problems
├── testing               the fake BFF and the test setup
└── generated             from the contract, not committed
```

| Folder                | May import, besides itself and libraries |
| --------------------- | ---------------------------------------- |
| `app`                 | `features`, `shared`                     |
| `features/households` | the other features, `shared`             |
| any other feature     | `shared`                                 |
| `shared`              | `generated`                              |
| test files            | also `testing`                           |
| `testing`             | anything                                 |

Types from `generated` may be used anywhere. Lint (`eslint.config.js`) refuses a file in another place, a folder inside a feature, JavaScript files, and imports that `shared` or a feature may not use. There it also refuses `import()`, which it cannot check: load pages on demand in `app`. No rule checks that production code never imports `testing`.

- A component, its API calls and its tests live together in their feature. Something moves to `shared` only when a second feature needs it.
- The file with a feature's API calls ends in `Calls.ts`, such as `memberCalls.ts`. Two files in a folder never differ only in upper and lower case: next to `Members.tsx`, macOS would load `members.ts` for `./Members`.
- Imports are relative. No `index.ts` files that only re-export.

## API calls

- Types come from `contracts/openapi.yaml`: `pnpm generate` writes `src/generated/api.ts`, and build, lint, typecheck and test run it first. Never edit or commit `src/generated/`.
- Every call goes through `client` in `src/shared/client.ts`, which adds the CSRF header to changes and sends the user to sign in on 401. Only `getMe` uses `anonymousClient`, because there a 401 means "signed out".
- Calls live in the feature's `*Calls.ts`, such as `src/features/households/householdCalls.ts`, one function per operation, returning `Result<T>`: the data, or the server's `Problem`. A `DELETE` has no data and goes through `withoutBody`. Components never call `client` themselves.
- `inventory` reads through TanStack Query, set up in `src/shared/queries.ts`: `queryFn` is a call wrapped in `unwrap`. After a change, invalidate the lists it touches, also when the person has left the page: `refreshAfterChange` does it for everything about an item. New features do the same.
- Using one and undoing go through `useTap`. It sends taps one after the other, keeps the key of a tap that got no answer, and shows the new amount before the list has loaded again. Its `say` shows any other message of the page in the same place.
- Changing an entry of the "to buy" list goes through `useEntryPatch`. It sends nothing twice at the same time, and `refusal` says who was faster, from the list as it is after the refusal. Adding one goes through `useNewEntry`.
- The home page reads through TanStack Query too, so that the number to buy is new when a person comes back to the browser tab. A household that was deleted leaves the cache in `useDeleted`.

## UI

- Controls a user's role does not allow are hidden. The server still checks every action, so hiding is a convenience, not security.
- A problem the user can fix is shown in words next to its field (`Problem.field`); anything else gets the words of `problemMessage` (`src/shared/problems.ts`).
- A form that can be refused uses `useRefocus`, so that the keyboard goes to the wrong field.
- Lists sorted by name go through `byName`: the database puts "Öl" after "Zucker".
- Plain CSS in `src/app/styles.css`, one column, usable from 360 px wide.
- The token of an invitation link is a secret: only `invitationToken.ts` takes it out of the address and keeps it, for at most a day and until sign-out, and it goes to the server in a request body, never in an address.

## Tests

- Component tests first, with `fakeBff` from `src/testing/testing.ts`, which answers by method and path.
- Find elements by role and visible name, as a person or a screen reader would.
