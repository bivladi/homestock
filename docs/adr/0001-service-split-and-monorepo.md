# 1. Split into a gateway, a Java monolith and a Python AI service, in one repository

Status: accepted · 2026-12-16

## Context

Homestock has two kinds of work with different needs. Stock, households and permissions need strict rules and transactions. The agent needs the Python ecosystem for language models, changes often, and depends on slow external calls. The browser needs one secure place to sign in. The system is run by very few people on a single machine.

## Decision

We build three services and a web app. The BFF handles sign-in and routing. One Java application, divided into modules with enforced boundaries, owns all business data. One Python service owns everything AI and reaches business data only through tools offered by Java. All of it lives in one repository.

## Alternatives considered

- **One Java application that also calls the model**: the least to run, with no network between the parts. Rejected because the agent and evaluation tools we want are much stronger in Python, and a change to a prompt would mean releasing the business application.
- **A microservice for each module**: each could be scaled and released alone. Rejected because the modules change together and share transactions, and running that many services on one machine brings cost without benefit.
- **A repository for each service**: clearer ownership and simpler builds. Rejected because a change to a contract usually touches several services and should be one pull request.

## Consequences

- Business rules have one home, so the agent cannot bypass them.
- The agent can be changed and released without touching business code.
- Calls between Java and Python can fail or be slow, and need timeouts, tokens and tracing that a single application would not need.
- The repository needs three toolchains, and scripts that work out what a change affects.
- Look at this again when a module needs to scale or be released on its own. The module boundaries make it possible to extract one.
