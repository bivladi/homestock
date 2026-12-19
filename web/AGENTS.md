# Web: rules for coding agents

The React app. It talks only to the BFF, which holds the tokens. To add or change an API operation, use the `add-endpoint` skill.

## API calls

- Types come from `contracts/openapi.yaml`: `pnpm generate` writes `src/generated/api.ts`, and build, lint, typecheck and test run it first. Never edit or commit `src/generated/`.
- Every call goes through `client` in `src/client.ts`, which adds the CSRF header to changes and sends the user to sign in on 401. Only `getMe` uses `anonymousClient`, because there a 401 means "signed out".
- Calls live in the feature's module, such as `src/households.ts`, one function per operation, returning `Result<T>`: the data, or the server's `Problem`. Components never call `client` themselves.

## UI

- Controls a user's role does not allow are hidden. The server still checks every action, so hiding is a convenience, not security.
- A problem the user can fix is shown in words next to its field (`Problem.field`); anything else shows "Something went wrong. Try again later."
- Plain CSS in `src/styles.css`, one column, usable from 360 px wide.

## Tests

- Component tests first, with `fakeBff` from `src/testing.ts`, which answers by method and path.
- Find elements by role and visible name, as a person or a screen reader would.
