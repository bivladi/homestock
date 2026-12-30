# 8. Input ports have their own records

Status: accepted · 2026-12-30

## Context

Input ports took and returned domain models ([ADR 6](0006-ports-and-adapters-in-the-java-app.md) left this open). Controllers built domain values and read their inner structure to fill the answers of the API. So a change inside the domain, such as splitting a record, had to be repeated in every controller that touched it. The web app was not affected: it knows only the contract.

The domain is still changing with every step, and the agent's tools will soon be a second caller of the same ports.

## Decision

- Input ports take and return records of their own: what is asked, such as `AddItem`, in `application.port.in.command`, and what is answered, such as `ItemView`, in `application.port.in.view`. A single value, such as a name, is passed as it is.
- Services build domain values from a request themselves, because the constructors check the rules. They turn the result into a view inside the transaction.
- Controllers only translate between these records and the contract.
- [MapStruct](https://mapstruct.org) generates the mappers. A field without a counterpart fails the build.
- Enums and exceptions of the domain stay visible outside. Their names are the words and error codes of the contract, so hiding them would only copy them.

`ArchitectureTest` refuses domain models in input ports and web adapters.

## Alternatives considered

- **Domain models on the ports, mappers beside the controllers**: the least code, and controllers would be tidy. Rejected because a change in the domain would still reach the web adapters.
- **Contract records on the ports**: one set of records less. Rejected because the application would depend on the HTTP API, and the agent's tools would have to speak it.
- **Mappers written by hand**: no library, and nothing generated to look into. Rejected because each new field needs the same dull edit in several places, and forgetting one is easy to miss.

## Consequences

- The domain can be reshaped without touching a controller, and all callers share the same simple records.
- A new field that people see now passes four places: domain, view, contract and web app. The build names a gap between view and contract, but not a new field of the domain that no view has.
- Many records look alike: `Item`, `ItemView` and the contract's `Item`.
- MapStruct is one more annotation processor, and its expressions are text that is only checked when the generated code compiles.
- Renaming a constant of a visible enum still reaches the contract. The build fails until it is mapped.
- Look at this again when views and contract records have stayed identical for a long time and there is still only one caller.
