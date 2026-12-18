# Code and dependency checks Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Before the login code is written, possible null errors, security flaws and vulnerable libraries are found automatically, and the serious ones block a merge.

**Architecture:** NullAway runs inside the Java compiler, so it works everywhere the build does. CodeQL, Dependabot and the dependency review are GitHub services: their settings live partly in the repository and partly in GitHub itself.

**Tech Stack:** NullAway with JSpecify, GitHub CodeQL, Dependabot, dependency review, Gradle dependency submission.

**Spec:** [docs/high-level-design.md](../high-level-design.md), section 11 ("security scans"). No step of [docs/specs/001-foundation.md](../specs/001-foundation.md) covers it, so Task 4 adds it there.

## Global Constraints

- Starts from `main` after the pull request of step 2 is merged, because it changes the same `ci.yml`. Branch: `phase-0/code-checks`.
- Every job in `ci.yml` runs on every pull request, and `ci` waits for all of them.
- Every GitHub Action is pinned by full commit id, with the version in a comment.
- No job that runs on a pull request gets write access to the repository.
- Settings on GitHub change only in the Finish section, with the owner's go-ahead.
- Commit messages follow Conventional Commits, without a `Co-Authored-By` line for an AI tool.

**Pinned versions** (checked 2026-12-17):

| What | Version |
|---|---|
| `com.uber.nullaway:nullaway` | 0.14.4 |
| Gradle plugin `net.ltgt.nullaway` | 3.3.0 |
| `actions/dependency-review-action` | v5.0.1, `bbc44d14a204704ccc493733616cd1e93a0321ec` |
| `gradle/actions/dependency-submission` | v6.5.0, `e8fca55a592a1b6a1217db26eec54c8faaf5aceb` |

JSpecify's version comes from Spring Boot.

## What blocks a merge

| Check | Looks at | Runs | Blocks a merge |
|---|---|---|---|
| NullAway | Our Java code | Every compile, also on the Mac | Yes, as a compile error |
| CodeQL | Java, Python, TypeScript, CI files | Pull requests, `main`, weekly | Yes, for errors and for security findings rated high or critical |
| Dependency review | Libraries a pull request adds or changes: Python, web, GitHub Actions | Pull requests | Yes, from severity moderate |
| Dependabot alerts | All libraries, including the ones our Java libraries bring in | After a merge, and whenever a new vulnerability is published | No, it opens an alert |
| Dependabot updates | New versions | Weekly | No, it opens pull requests |

## Decisions in this plan

| Decision | Reason |
|---|---|
| **Vulnerable Java libraries are reported after the merge, not before** | GitHub cannot read them from Gradle files. The build has to report them, which needs write access, and code from a pull request should not run with that |
| CodeQL uses GitHub's default setup, not our own workflow | Nothing to maintain, and it picks up new languages itself. The price: the setting is not visible in the repository, so the README states it |
| CodeQL uses the `extended` set of queries | It finds more. If it produces many false alarms, go back to the default set |
| NullAway checks everything in `dev.homestock` | No package has to opt in, so none can be forgotten |
| Updates wait until a version is 7 days old | Most hijacked releases are found within days. Security fixes do not wait |
| PMD, Checkstyle, SpotBugs and SonarQube are left out | They mostly repeat Error Prone, Spotless and CodeQL |

## Review Focus

1. **A check that finds nothing because it does not run.** Each one is shown to catch a planted problem. (Tasks 1 and Finish)
2. **A push to `main`** has no pull request to compare, so the dependency review must not fail there. (Task 2)
3. **Dependabot proposes TypeScript 6.1**, which our linter does not support, or **a new Postgres major version**, which cannot read existing data. (Task 3)
4. **A new project folder** is added without Dependabot covering it. (Task 3)
5. **Test code and generated code** should not need annotations just to satisfy NullAway. (Task 1)

---

### Task 1: NullAway

**Files:**
- Modify: `gradle/libs.versions.toml`, `build-logic/build.gradle.kts`, `build-logic/src/main/kotlin/homestock.java-conventions.gradle.kts`

This was tried in a copy of the repository: the current code compiles unchanged, and both planted errors below were refused.

- [ ] **Step 1: Plant the problem.** Add a temporary class in `backend/` that calls `.length()` on the result of `map.get(...)`, and on the result of a method marked `@Nullable`.

Run: `./gradlew :backend:compileJava`
Expected: SUCCESS. The mistakes go unnoticed today.

- [ ] **Step 2: Turn it on** in the shared conventions: severity error, JSpecify mode, `annotatedPackages` = `dev.homestock`, off for test code. Add `org.jspecify:jspecify` as `compileOnly`, so `@Nullable` can be used in every project.

Run: `./gradlew :backend:compileJava`
Expected: FAIL with two `[NullAway]` errors.

- [ ] **Step 3: Remove the temporary class.** Run `just lint-java test-java`. Expected: PASS.

- [ ] **Step 4: Commit** `build: refuse possible null errors in java`

---

### Task 2: Dependency review and submission

**Files:**
- Modify: `.github/workflows/ci.yml`
- Create: `.github/workflows/dependency-submission.yml`
- Test: `tests/test_workflows.py`

- [ ] **Step 1: Write the failing tests**

- `test_dependency_review_blocks_vulnerable_libraries`: the job `dependencies` in `ci.yml` has a dependency review step with `fail-on-severity: moderate`.
- `test_pull_requests_get_no_write_access`: in every workflow that runs on pull requests, no permission is `write`, for the workflow or for a job.

Run: `just test-fast-tooling`. Expected: the first one FAILS. The second passes at once and protects the rule from now on.

- [ ] **Step 2: Add the job `dependencies`.** It always runs, as every job must. Its review step has `if: github.event_name == 'pull_request'`, because on `main` there is nothing to compare. Add it to `needs` of `ci`.

- [ ] **Step 3: Add `dependency-submission.yml`.** Runs on pushes to `main` only, with `contents: write`, on Java 25. It reports the libraries of `bff/` and `backend/`, without those used only by tests or by the build itself.

- [ ] **Step 4: Run `just lint-tooling test-tooling`.** Expected: PASS.

- [ ] **Step 5: Commit** `ci: refuse pull requests that add vulnerable libraries`

---

### Task 3: Dependabot

**Files:**
- Create: `.github/dependabot.yml`
- Test: `tests/test_dependabot.py`

- [ ] **Step 1: Write the failing test**

`test_every_dependency_file_is_covered` finds these files with `git ls-files` and checks that their folder is listed under the right ecosystem:

| Files | Ecosystem |
|---|---|
| `settings.gradle.kts` | `gradle` |
| `uv.lock` | `uv` |
| `pnpm-lock.yaml` | `npm` |
| `compose*.yaml` | `docker-compose` |
| `.github/workflows/*.yml` (listed as `/`), `action.yml` | `github-actions` |

Run: `just test-fast-tooling`. Expected: FAIL, the file does not exist.

- [ ] **Step 2: Write `dependabot.yml`.** Weekly, `cooldown` of 7 days, commit prefix `build`. Small updates (minor and patch) of one ecosystem come as one pull request, major ones separately. Ignored: `typescript` from 6.1, and major versions of `postgres`.

- [ ] **Step 3: Run `just lint-tooling test-tooling`.** Expected: PASS.

- [ ] **Step 4: Commit** `ci: keep dependencies up to date with dependabot`

Dependabot does not see the versions written in the `justfile`, the `env` block of `ci.yml` and the gitleaks action. Those stay manual.

---

### Task 4: Documentation

**Files:**
- Modify: `docs/specs/001-foundation.md`, `docs/high-level-design.md`, `README.md`, `AGENTS.md`

- [ ] **Step 1:** Add the table "What blocks a merge" to the spec as section 3.10, name the tools in sections 10 and 11 of the design, and list the GitHub settings from the Finish section in the README.
- [ ] **Step 2:** Add to `AGENTS.md`: mark a value that may be null with JSpecify's `@Nullable`; never silence a finding without a comment that says why.
- [ ] **Step 3:** Run `just lint test`. Expected: PASS.
- [ ] **Step 4: Commit** `docs: describe code and dependency checks`

---

## Finish

- [ ] Independent review of the branch, one round of fixes, then `prepare-pr`.

With the owner's go-ahead, in this order:

- [ ] **Change the settings on GitHub:**
  1. Turn on Dependabot alerts and security updates. This also turns on the list of libraries that the dependency review needs. GitHub does not return that list for our repository today.
  2. Turn on CodeQL's default setup with the `extended` queries.
- [ ] **Wait until CodeQL has scanned `main` once.** It scans a pull request only when the pull request is opened or gets a new commit, not when it is reopened. A pull request opened earlier stays unscanned until its next commit.
- [ ] **Push the branch and open the pull request.** Expected: `ci` passes, and CodeQL reports results.
- [ ] **Add the CodeQL rule to "Protect main"**, once CodeQL has reported at least once: errors, and security findings rated high or critical.
- [ ] **Prove that it blocks.** Open a throwaway pull request that adds an old web library with a known vulnerability and a small piece of code with an obvious injection flaw, neither of which is ever deployed. Expected: both checks fail and merging is blocked. Close it without merging and delete its branch.
- [ ] The owner reviews and merges.
- [ ] **After the merge:** check that GitHub lists Java libraries that only Spring brings in, and look at the first Dependabot pull requests.

**Done when:** a planted null error, a planted security flaw and a vulnerable library were each refused.
