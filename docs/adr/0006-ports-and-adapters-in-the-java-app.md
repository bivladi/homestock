# 6. Structure the Java app's modules as ports and adapters

Status: accepted · 2026-12-26

## Context

The modules of the Java app had four layers: `api`, `application`, `domain` and `infrastructure`. Dependencies already pointed inward, but the packages did not show what a module offers and what it needs. Controllers depended on concrete services. One repository interface covered households and memberships, and `domain` and `infrastructure` each mixed several kinds of classes. Transactions started in a service in one module and in a repository in the other. Invitations, and later the agent's tools, will add more ways into and out of the same rules.

## Decision

Each business module has three parts: `domain` with the rules, `application` with ports and services, and `adapter` with everything that touches the outside.

- Adapters on the way in, such as controllers, call **input ports**. There is one per feature, such as `ManageMembers`. Services implement them.
- Services call **output ports**, such as `MembershipStore`. Adapters on the way out implement them.
- Transactions start in the services, one per use case. Persistence adapters refuse to run without one.
- A module publishes an input port to other modules by naming its package with Spring Modulith's `@NamedInterface`. `identity` does this with `CurrentUser`.

The packages and rules are in [`backend/AGENTS.md`](../../backend/AGENTS.md), and `ArchitectureTest` enforces most of them. `security` holds only configuration, and the BFF has no business rules, so neither has ports.

## Alternatives considered

- **Keeping the four layers**: fewer packages and interfaces, and already in place. Rejected because nothing in them shows what a module offers and what it needs.
- **One input port per use case**: a caller depends on exactly what it uses. Rejected because step 5b would bring it to 12 interfaces, and rules shared by all member changes would be spread over several classes.

## Consequences

- A new way in, such as an event or an agent's tool, calls the same ports as the web API.
- Services can be tested with simple stand-ins for their output ports, without Spring.
- A forgotten transaction fails at once instead of losing a lock.
- There are more packages and more interfaces with a single implementation.
- Entities and Spring Data interfaces must be `public`, because their adapter is in another package. A test keeps other code away from them, not the compiler.
- Look at this again when an input port serves callers that need only a part of it.
