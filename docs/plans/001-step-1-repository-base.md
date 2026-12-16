# Phase 0, step 1: Repository base Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A repository where the Java, Python and web projects build and test with one set of commands, guarded by hooks and CI.

**Architecture:** Four buildable units (`bff/` and `backend/` in one Gradle build, `agent/` with uv, `web/` with pnpm) sit behind one `justfile`. One script decides which projects a change affects, and both the pre-push hook and CI use it. Hook logic is plain Python, so it can be tested.

**Tech Stack:** Java 25, Spring Boot, Gradle; Python 3.13, FastAPI, uv; TypeScript, React, Vite, pnpm; just, gitleaks, GitHub Actions.

**Spec:** [docs/specs/001-foundation.md](../specs/001-foundation.md), sections 3.8, 3.9, 4 and step 1 of section 5

## Global Constraints

- Java base package: `dev.homestock`. One Gradle build in the repository root covers `bff/` and `backend/`.
- Gradle fetches Java 25 and uv fetches Python 3.13.
- Licence: Apache 2.0.
- No instruction file is longer than 200 lines.
- Tests run at push, not at commit. CI repeats the secret scan, format checks and tests.
- Generated code is git-ignored.
- Hook and helper scripts use only the Python standard library and run on Python 3.9, the version macOS provides.
- Every GitHub Action is pinned by full commit id, with the version in a comment.
- Commit messages follow Conventional Commits. They carry no `Co-Authored-By` line for Claude or any other AI tool.
- A commit that adds a skill or hook says in its body which repeated work, mistake or risk prompted it.
- Work happens on the branch `phase-0/step-1-repository-base`. Nothing is pushed before the Finish section.

**Pinned versions** (checked 2026-12-16):

| Area | Versions |
|---|---|
| Java | Gradle 9.9.4, Spring Boot 4.2.0, Error Prone 2.54.0 with plugin `net.ltgt.errorprone` 5.2.0, Spotless 8.12.0, foojay resolver 1.0.0 |
| Python | FastAPI 0.168.1, uvicorn 0.58.0, httpx2 2.18.1, ruff 0.17.7, mypy 2.4.1, pytest 9.2.0 |
| Web | Node 26, pnpm 12.29.0, Vite 8.4.4, React 19.3.1, TypeScript **6.0.3**, ESLint 10.17.0, typescript-eslint 8.76.0, Vitest 5.1.2, Prettier 3.10.3 |
| Tools | just 1.59.0, gitleaks 8.30.1, uv 0.13.16 in CI and at least 0.10 locally, actionlint-py 1.7.12.25 |

TypeScript stays at 6.0.3 because typescript-eslint 8.76.0 supports only versions below 6.1.

## Review Focus

1. **A hook started from an IDE** has a short `PATH` without Homebrew. The checks should still run. (Task 6)
2. **Git sets `GIT_DIR` and similar variables inside hooks.** Tests started by a hook must not touch the real repository. (Task 6)
3. **A required tool is missing.** The hook should refuse and say what to install, not pass silently. (Task 6)
4. **Unusual files:** names with spaces, deleted files, and files moved between projects. (Tasks 5 and 6)
5. **Unusual pushes:** a new branch, a deleted branch, or a base commit that is not available locally. (Tasks 5 and 6)

## Before starting

The person running this installs the missing tools and checks which email address git will publish, because the repository will be public:

```bash
brew install just pnpm gh gitleaks
```

```bash
git config --global user.email
```

To keep a private address out of the history, set GitHub's `…@users.noreply.github.com` address for this repository in Task 1.

## File structure

| Path | Responsibility |
|---|---|
| `settings.gradle.kts`, `gradle/libs.versions.toml`, `gradlew` | The Java build and its versions |
| `build-logic/` | Shared Java conventions: toolchain, formatting, static checks |
| `backend/`, `bff/`, `agent/`, `web/` | The four projects |
| `justfile` | The only commands people, agents and CI need |
| `scripts/changed_projects.py` | Maps changed paths to projects |
| `scripts/check_tools.py` | Reports missing tools |
| `scripts/hooks/` | Logic of the git hooks |
| `.githooks/` | Two-line launchers for that logic |
| `.claude/` | Claude Code settings, format hook, skills |
| `tests/` | Tests for scripts, hooks, docs and workflows |
| `.github/` | CI and pull request template |
| `docs/adr/` | Decisions |

Folders such as `contracts/`, `deploy/` and `evals/` are created when their first file is needed.

---

### Task 1: Git repository

**Files:**
- Create: `LICENSE`, `.gitignore`, `.gitattributes`, `.editorconfig`

- [ ] **Step 1: Create the repository with the existing documents as its first commit**

```bash
git init -b main
git add docs
git commit -m "docs: add high-level design, phase 0 spec and step 1 plan"
git switch -c phase-0/step-1-repository-base
```

- [ ] **Step 2: Add the four files**

- `LICENSE`: the unmodified Apache 2.0 text from `https://www.apache.org/licenses/LICENSE-2.0.txt`.
- `.gitignore`: `build/`, `.gradle/`, `.kotlin/`, `.venv/`, `__pycache__/`, `.pytest_cache/`, `.mypy_cache/`, `.ruff_cache/`, `node_modules/`, `dist/`, `*.tsbuildinfo`, `.env`, `.env.*` with `!.env.example`, `.idea/`, `.vscode/`, `.DS_Store`, `.superpowers/`, `.claude/settings.local.json`, `.claude/worktrees/`.
- `.gitattributes`: `* text=auto eol=lf`, `gradlew text eol=lf`, `*.bat text eol=crlf`, `*.jar binary`.
- `.editorconfig`: UTF-8, LF, final newline, no trailing spaces except in Markdown; 2 spaces by default, 4 for `*.py` and `justfile`.

- [ ] **Step 3: Verify**

Run: `touch .env && git status --short && rm .env`
Expected: the four new files are listed, `.env` is not.

- [ ] **Step 4: Commit** `chore: add licence and git settings`

---

### Task 2: Java projects

**Files:**
- Create: `settings.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `gradlew`, `gradlew.bat`, `gradle/wrapper/*`
- Create: `build-logic/settings.gradle.kts`, `build-logic/build.gradle.kts`, `build-logic/src/main/kotlin/homestock.java-conventions.gradle.kts`
- Create: `backend/build.gradle.kts`, `backend/src/main/java/dev/homestock/HomestockApplication.java`, `backend/src/main/resources/application.yaml`
- Create: `bff/build.gradle.kts`, `bff/src/main/java/dev/homestock/bff/BffApplication.java`, `bff/src/main/resources/application.yaml`
- Test: `backend/src/test/java/dev/homestock/HomestockApplicationTest.java`, `bff/src/test/java/dev/homestock/bff/BffApplicationTest.java`

**Interfaces:**
- Produces: Gradle projects `:backend` and `:bff`; plugin id `homestock.java-conventions`; tasks `test`, `spotlessCheck`, `spotlessApply`, `assemble` from the root. `HomestockApplication` sits in `dev.homestock`, so later modules are direct subpackages, as Spring Modulith expects.

- [ ] **Step 1: Add the Gradle wrapper**

Gradle is not installed. Download the 9.9.4 distribution to a temporary folder outside the repository, check it against its published `.sha256` file, and run `gradle wrapper` from it. Set `distributionSha256Sum` in `gradle-wrapper.properties`.

Run: `./gradlew --version`
Expected: `Gradle 9.9.4`

- [ ] **Step 2: Configure the build**

- Root project name `homestock`; foojay resolver plugin; `includeBuild("build-logic")`; `include("bff", "backend")`.
- `gradle.properties`: configuration cache, build cache and parallel execution on.
- Convention plugin: Java 25 toolchain, UTF-8, `-parameters`, JUnit Platform, Error Prone with its default errors failing the build, Spotless with `googleJavaFormat()` for Java and `ktlint()` for `*.gradle.kts`.
- Both projects use `spring-boot-starter-webmvc`, `spring-boot-starter-actuator` and, for tests, `spring-boot-starter-webmvc-test`. All versions come from `gradle/libs.versions.toml`.

- [ ] **Step 3: Write one failing test in each project**

```java
@SpringBootTest(webEnvironment = RANDOM_PORT)
class HomestockApplicationTest {
  @LocalServerPort int port;

  @Test
  void healthEndpointReportsUp() {
    var response =
        RestClient.create("http://localhost:" + port)
            .get().uri("/actuator/health").retrieve().toEntity(String.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).contains("\"status\":\"UP\"");
  }
}
```

`BffApplicationTest` is the same test in `dev.homestock.bff`.

- [ ] **Step 4: Run and see both fail**

Run: `./gradlew test`
Expected: FAIL, no `@SpringBootConfiguration` found.

- [ ] **Step 5: Add both application classes and `application.yaml`**

Set `spring.application.name` to `homestock-core` and `homestock-bff`, `spring.threads.virtual.enabled: true`, and ports 8082 (backend) and 8083 (bff).

- [ ] **Step 6: Run and see both pass**

Run: `./gradlew spotlessApply test`
Expected: `BUILD SUCCESSFUL`, 2 tests passed.

- [ ] **Step 7: Prove that formatting is enforced**

Add extra spaces to one Java file, run `./gradlew spotlessCheck`, expect FAIL naming that file, then undo the change.

- [ ] **Step 8: Commit** `build: add java backend and bff projects`

---

### Task 3: Python project

**Files:**
- Create: `agent/pyproject.toml`, `agent/uv.lock`, `agent/.python-version`
- Create: `agent/src/homestock_agent/__init__.py`, `agent/src/homestock_agent/app.py`, `agent/src/homestock_agent/py.typed`
- Test: `agent/tests/unit/test_health.py`

**Interfaces:**
- Produces: `create_app() -> FastAPI` in `homestock_agent.app`; the folder `agent/tests/unit` for tests that need no Docker.

- [ ] **Step 1: Set up the project**

`requires-python = ">=3.13,<3.14"`, `src` layout, dev dependencies in the `dev` group, mypy `strict = true` over `src` and `tests`. Ruff: line length 100, rule sets `E,F,I,UP,B,SIM,ASYNC,S,RUF`, with `S101` (assert) allowed in tests.

- [ ] **Step 2: Write the failing test**

```python
def test_health_reports_up() -> None:
    response = TestClient(create_app()).get("/health")
    assert response.status_code == 200
    assert response.json() == {"status": "UP"}
```

- [ ] **Step 3: Run and see it fail**

Run: `cd agent && uv run pytest tests/unit -v`
Expected: FAIL, `homestock_agent.app` cannot be imported.

- [ ] **Step 4: Implement `create_app() -> FastAPI` in `app.py`** with `GET /health`.

- [ ] **Step 5: Run and see everything pass**

Run: `cd agent && uv run pytest tests/unit -v && uv run ruff check . && uv run ruff format --check . && uv run mypy`
Expected: 1 passed, no findings.

- [ ] **Step 6: Commit** `build: add python agent project`

---

### Task 4: Web project

**Files:**
- Create: `web/package.json`, `web/pnpm-lock.yaml`, `web/.nvmrc`, `web/index.html`, `web/vite.config.ts`, `web/tsconfig.json`, `web/eslint.config.js`, `web/.prettierrc.json`, `web/.prettierignore`
- Create: `web/src/main.tsx`, `web/src/App.tsx`, `web/src/test-setup.ts`
- Test: `web/src/App.test.tsx`

**Interfaces:**
- Produces: component `App` (named export from `web/src/App.tsx`); package scripts `dev`, `build`, `lint`, `typecheck`, `format`, `format:check`, `test`.

- [ ] **Step 1: Set up the project**

`"packageManager": "pnpm@12.29.0"`, `"engines": {"node": ">=26"}`, `.nvmrc` with `26`, exact versions without `^`. TypeScript `strict` and `noUncheckedIndexedAccess`. ESLint uses typescript-eslint's `strictTypeChecked` and the React hooks rules. Vitest uses jsdom and React Testing Library.

- [ ] **Step 2: Write the failing test**

```tsx
it("shows the product name", () => {
  render(<App />);
  expect(screen.getByRole("heading", { name: "Homestock" })).toBeInTheDocument();
});
```

- [ ] **Step 3: Run and see it fail**

Run: `pnpm --dir web test`
Expected: FAIL, `./App` cannot be resolved.

- [ ] **Step 4: Implement `App` and `main.tsx`.** The page shows only the heading. The sign-in button comes with step 3 of the phase.

- [ ] **Step 5: Run and see everything pass**

Run: `pnpm --dir web test && pnpm --dir web lint && pnpm --dir web typecheck && pnpm --dir web format:check && pnpm --dir web build`
Expected: 1 passed, no findings, `web/dist` created.

- [ ] **Step 6: Commit** `build: add web project`

---

### Task 5: Commands and change detection

**Files:**
- Create: `justfile`, `ruff.toml`, `scripts/changed_projects.py`, `scripts/check_tools.py`
- Test: `tests/conftest.py`, `tests/test_changed_projects.py`, `tests/test_check_tools.py`

**Interfaces:**
- Produces:
  - `projects_for(paths: Iterable[str]) -> list[str]`: a subset of `["java", "agent", "web", "tooling"]`, always in that order
  - `changed_paths(base: str, head: str, root: Path) -> list[str] | None`: `None` when `base` is not available
  - Command line: `python3 scripts/changed_projects.py --base SHA [--head SHA] [--format plain|github]`. `plain` prints names separated by spaces; `github` prints one `java=true` or `java=false` line per project.
  - `missing_tools(which: Callable[[str], str | None]) -> list[str]` in `check_tools.py`
  - Recipes `lint-X`, `test-fast-X`, `test-X` and `format-X` for X in `java`, `agent`, `web`, `tooling`; `lint`, `test-fast`, `test`, `format` for all; `setup`
  - Fixtures in `tests/conftest.py`: `repo_copy` (a temporary git repository with the current tracked and untracked, non-ignored files, hooks enabled, one commit) and `clean_git_env` (applied to every test; removes all `GIT_*` variables)

- [ ] **Step 1: Write the failing tests**

```python
@pytest.mark.parametrize(
    ("paths", "expected"),
    [
        (["backend/src/A.java"], ["java"]),
        (["bff/build.gradle.kts"], ["java"]),
        (["build-logic/x.kts"], ["java"]),
        (["gradle/libs.versions.toml", "settings.gradle.kts", "gradlew"], ["java"]),
        (["agent/src/a.py"], ["agent"]),
        (["web/src/App.tsx"], ["web"]),
        (["contracts/openapi.yaml"], ["java", "web"]),
        (["scripts/check_tools.py"], ["tooling"]),
        ([".claude/skills/write-adr/SKILL.md"], ["tooling"]),
        (["docs/adr/0001-x.md", "AGENTS.md", "CLAUDE.md"], ["tooling"]),
        (["agent/CLAUDE.md"], ["agent", "tooling"]),
        (["docs/specs/001-foundation.md", "README.md", "LICENSE"], []),
        (["justfile"], ["java", "agent", "web", "tooling"]),
        ([".github/workflows/ci.yml"], ["java", "agent", "web", "tooling"]),
        (["something/new.txt"], ["java", "agent", "web", "tooling"]),
        (["web/a file.ts", "agent/b.py"], ["agent", "web"]),
        ([], []),
    ],
)
def test_projects_for(paths, expected): ...
```

An unknown path selects every project, so a forgotten rule costs time rather than hiding a failure.

Further tests:
- `test_move_between_projects_selects_both`: after `git mv agent/x.py web/x.py`, the result contains both `agent` and `web`.
- `test_deleted_file_selects_its_project`.
- `test_unknown_base_selects_everything`: with `--base` set to 40 `f` characters, the command prints all four names and exits 0.
- `test_github_format`: a change in `web/` prints `java=false`, `agent=false`, `web=true`, `tooling=false`, one per line.
- `test_missing_tools_lists_only_missing`: `which` finds everything except `gitleaks` and `pnpm`, so the result is `["gitleaks", "pnpm"]`.

- [ ] **Step 2: Run and see them fail**

Run: `uv run --no-project --python 3.13 --with pytest==9.2.0 pytest tests -v`
Expected: FAIL, the modules do not exist.

- [ ] **Step 3: Implement both scripts**

Compare with `git diff --name-only --no-renames -z base...head`, so a moved file reports its old and its new path. Required tools: `git`, `java`, `uv`, `node`, `pnpm`, `gitleaks`, `docker`. `check_tools.py` prints one `brew install` command for what is missing and exits 1.

- [ ] **Step 4: Write the `justfile`**

| Recipe | Runs |
|---|---|
| `lint-java` | `./gradlew spotlessCheck compileTestJava` (Error Prone runs in the compiler) |
| `lint-agent` | ruff check, ruff format check, mypy |
| `lint-web` | lint, typecheck, format check |
| `lint-tooling` | ruff check and format check on `scripts`, `tests`, `.claude/hooks`; `uvx --from actionlint-py==1.7.12.25 actionlint` |
| `test-fast-X` | The unit tests from Tasks 2 to 4; for `tooling`, the command in step 2 |
| `test-X` | The same as `test-fast-X`, until integration tests arrive in step 2 of the phase |
| `setup` | `check_tools.py`, `git config core.hooksPath .githooks`, then installs Python and web dependencies |

`ruff.toml` in the root sets `target-version = "py39"`, line length 100 and the rule sets `E,F,I,UP,B,SIM,RUF`, and excludes `agent`, which has its own settings. Skip folders in `lint-tooling` until they exist. `up`, `down`, `infra` and `e2e` from the spec are added in the later steps that need them.

- [ ] **Step 5: Run and see everything pass**

Run: `just lint && just test`
Expected: exit code 0.

- [ ] **Step 6: Commit** `build: add project commands and change detection`

---

### Task 6: Git hooks

**Files:**
- Create: `.githooks/pre-commit`, `.githooks/pre-push`, `scripts/hooks/common.py`, `scripts/hooks/pre_commit.py`, `scripts/hooks/pre_push.py`
- Test: `tests/test_pre_commit.py`, `tests/test_pre_push.py`

**Interfaces:**
- Consumes: `projects_for`, `changed_paths`, the `lint-X` and `test-fast-X` recipes, the `repo_copy` fixture
- Produces: `tool_env(keep_git: bool) -> dict[str, str]` in `common.py`

- [ ] **Step 1: Write the failing commit tests**

All use `repo_copy` and a real `git commit`:

| Test | Expected |
|---|---|
| `test_refuses_a_secret` | Exit code not 0, output mentions `gitleaks`, and the secret itself is not printed |
| `test_refuses_a_badly_formatted_python_file` | Exit code not 0, output names the file and `just format` |
| `test_accepts_clean_files_with_spaces_in_the_name` | Exit code 0 |
| `test_accepts_a_deleted_file` | Exit code 0 |
| `test_refuses_when_gitleaks_is_missing` | Exit code not 0, output contains `just setup` |
| `test_works_with_a_short_path` | With `PATH=/usr/bin:/bin`, a secret is still refused by gitleaks |
| `test_accepts_a_failing_unit_test` | Exit code 0, because tests run at push |
| `test_java_files_use_spotless` | `checks_for(["backend/src/A.java"])` returns one check that runs `./gradlew spotlessCheck` |

Build the fake secret while the test runs (`"ghp_"` plus 36 random letters and digits from a fixed seed). Written out in the file, it would trip our own scan.

- [ ] **Step 2: Write the failing push tests**

The first four put a stub `just` first in `PATH`, which records its arguments:

| Test | Expected |
|---|---|
| `test_new_branch_checks_only_changed_projects` | Changing `agent/` on a new branch runs `lint-agent test-fast-agent` |
| `test_docs_only_push_runs_nothing` | The stub is not called, exit code 0 |
| `test_deleting_a_remote_branch_runs_nothing` | The stub is not called, exit code 0 |
| `test_child_commands_get_no_git_variables` | With `GIT_DIR` set, the stub sees no `GIT_DIR`, `GIT_INDEX_FILE` or `GIT_WORK_TREE` |
| `test_failing_unit_test_stops_the_push` | Real `just`, a failing test in `agent/tests/unit`, a local bare remote: exit code not 0, and the remote has no new branch |

- [ ] **Step 3: Run and see them fail**

Run: `just test-fast-tooling`
Expected: FAIL, the hooks do not exist.

- [ ] **Step 4: Implement the hooks**

- Each launcher is `#!/bin/sh` and one `exec python3` line.
- `tool_env` **appends** `/opt/homebrew/bin`, `/usr/local/bin` and `~/.local/bin` to `PATH`, so a tool chosen by the user still comes first.
- Pre-commit runs `gitleaks git --pre-commit --staged --redact --no-banner` with git's variables kept, because `git commit <file>` uses a temporary index. Formatters run without them.
- `checks_for(paths: list[str]) -> list[Check]` selects format checks: ruff for `*.py`, Prettier for files in `web/`, Spotless for `*.java` and `*.kts`. All checks run, and all failures are reported together.
- Format checks read the working copy. If a file is only partly staged, CI remains the reliable check.
- Pre-push compares with the remote commit, then with the merge base of `origin/main`, and otherwise checks every project. It warns when there are uncommitted changes, because tests run on the working copy.

- [ ] **Step 5: Run and see everything pass**

Run: `just setup && just lint-tooling test-fast-tooling`
Expected: exit code 0. `git config core.hooksPath` prints `.githooks`.

- [ ] **Step 6: Commit** `build: add commit and push hooks`. This commit is the first one checked by the new hook.

---

### Task 7: Claude Code format hook

**Files:**
- Create: `.claude/settings.json`, `.claude/hooks/format_on_edit.py`
- Test: `tests/test_format_on_edit.py`

**Interfaces:**
- Consumes: `tool_env` from `scripts/hooks/common.py`, the `repo_copy` fixture

- [ ] **Step 1: Write the failing tests.** Each sends hook input such as `{"tool_name": "Edit", "tool_input": {"file_path": "…"}}` to the script:

| Test | Expected |
|---|---|
| `test_formats_a_python_file` | `x=1` becomes `x = 1` |
| `test_formats_a_web_file` | `const a={b:1}` becomes `const a = { b: 1 };` |
| `test_leaves_java_and_other_files_alone` | File unchanged |
| `test_ignores_files_outside_the_repository` | File unchanged |
| `test_never_fails_on_broken_code_or_bad_input` | Exit code 0 for a Python file with a syntax error, for a missing file and for invalid JSON |

- [ ] **Step 2: Run `just test-fast-tooling`.** Expected: FAIL, the script does not exist.

- [ ] **Step 3: Implement the script and register it**

```json
{
  "hooks": {
    "PostToolUse": [
      {
        "matcher": "Edit|Write",
        "hooks": [
          {
            "type": "command",
            "command": "python3 \"$CLAUDE_PROJECT_DIR\"/.claude/hooks/format_on_edit.py",
            "timeout": 30
          }
        ]
      }
    ]
  }
}
```

- [ ] **Step 4: Run `just lint-tooling test-fast-tooling`.** Expected: exit code 0.

- [ ] **Step 5: Commit** `build: format files after claude edits them`

---

### Task 8: Instructions and architecture decisions

**Files:**
- Create: `AGENTS.md`, `CLAUDE.md`, `.claude/skills/write-adr/SKILL.md`
- Create: `docs/adr/0001-service-split-and-monorepo.md`, `docs/adr/0002-bff-on-web-mvc.md`, `docs/adr/0003-outbox-without-a-broker.md`, `docs/adr/0004-token-exchange-and-internal-user-ids.md`
- Test: `tests/test_docs.py`

- [ ] **Step 1: Write the failing tests**

- `test_adrs_follow_the_format`: at least 4 files match `docs/adr/NNNN-*.md`, numbered from 0001 without gaps. Each has a title `# N. …`, a `Status:` line with a date, and the sections `Context`, `Decision`, `Alternatives considered` and `Consequences`, in that order and not empty.
- `test_instruction_files_are_short`: every `AGENTS.md` and `CLAUDE.md` has at most 200 lines.
- `test_claude_md_has_the_required_rules`: `CLAUDE.md` contains `@AGENTS.md`, `docs/specs/`, `docs/plans/` and `prepare-pr`.
- `test_skills_have_name_and_description`: every `.claude/skills/*/SKILL.md` starts with frontmatter whose `name` matches its folder and whose `description` is not empty.

- [ ] **Step 2: Run `just test-fast-tooling`.** Expected: FAIL, the files do not exist.

- [ ] **Step 3: Write `AGENTS.md`** with these parts: what Homestock is (two sentences and a link to the design); what each folder is for; the `just` commands; and the rules:
  - Java owns business data, Python owns AI data, and neither reads the other's schema.
  - The browser calls only the BFF, and tokens never reach it.
  - Nothing the agent proposes is written before the user approves.
  - Write the test first. Never bypass a failing hook with `--no-verify`.
  - No secrets, personal data or prompt text in code, logs or test data.
  - A decision with lasting impact gets an ADR.

- [ ] **Step 4: Write `CLAUDE.md`:** the import of `AGENTS.md`; specs go to `docs/specs/` and plans to `docs/plans/`, not to the superpowers default folders; commit messages get no AI `Co-Authored-By` line; run `prepare-pr` after the final review and before deleting the superpowers working folder.

- [ ] **Step 5: Write the `write-adr` skill with superpowers:writing-skills**

It takes the next free number, uses the format from step 1, requires at least two real alternatives with the reason each was rejected, and requires at least one negative consequence.

- [ ] **Step 6: Write the four ADRs with the skill.** The decisions come from the design. Cover these alternatives:

| ADR | Alternatives |
|---|---|
| 1 | One Java application that also calls the LLM; a microservice per module; separate repositories |
| 2 | Tokens in the browser without a BFF; the reactive gateway with Redis sessions |
| 3 | Kafka or RabbitMQ; calling Python directly after the change; Python polling Java |
| 4 | Passing the user's login token to every service; a technical account for the agent; Keycloak's preview delegation; using Keycloak's user id as our own |

- [ ] **Step 7: Run `just lint-tooling test-fast-tooling`.** Expected: exit code 0.

- [ ] **Step 8: Commit** `docs: add agent instructions and first decisions`

---

### Task 9: Pull request template and `prepare-pr`

**Files:**
- Create: `.github/pull_request_template.md`, `.claude/skills/prepare-pr/SKILL.md`
- Modify: `tests/test_docs.py`

- [ ] **Step 1: Write the failing test** `test_pull_request_template_has_four_parts`: the headings are exactly `Spec and plan`, `Decisions`, `Problems found`, `Verification`, in that order. The table under `Problems found` has the columns `Problem`, `Found by` and `Resolution`.

- [ ] **Step 2: Run `just test-fast-tooling`.** Expected: FAIL.

- [ ] **Step 3: Write the template.** A comment under `Found by` names the allowed values: tests, AI review, person.

- [ ] **Step 4: Write the `prepare-pr` skill with superpowers:writing-skills**

It must:
1. Read `.superpowers/sdd/<plan name>/progress.md`. If the folder is gone, use the commits and the conversation, and say in the draft that the log was not available.
2. Copy every `Ruling:` line into `Decisions`, with its reason and its cost if wrong.
3. List review findings under `Problems found`. Never invent one, and write "None recorded" when there are none.
4. Put only commands that were actually run, with their results, under `Verification`.
5. Write the draft to `.superpowers/pr/<branch, with / replaced by ->.md` and show it.
6. Not push, not open a pull request, and not delete anything.

- [ ] **Step 5: Try the skill on two made-up logs in a temporary folder:** one with two rulings and one finding, one that is missing. Expected: both rulings and the finding appear in the first draft; the second draft says the log was not available and invents nothing.

- [ ] **Step 6: Run `just lint-tooling test-fast-tooling`.** Expected: exit code 0.

- [ ] **Step 7: Commit** `docs: add pull request template and prepare-pr skill`

---

### Task 10: CI and README

**Files:**
- Create: `.github/workflows/ci.yml`, `.github/actions/install-gitleaks/action.yml`, `README.md`
- Test: `tests/test_workflows.py`

**Interfaces:**
- Consumes: `changed_projects.py --format github`, the `lint-X` and `test-X` recipes
- Produces: the job named `ci`, the only check that `main` requires

- [ ] **Step 1: Write the failing tests**

- `test_actions_are_pinned`: every `uses:` in `.github/` is a local path or ends with a 40-character commit id followed by a `# v…` comment.
- `test_final_job_waits_for_all_others`: the `needs` list of job `ci` equals all other jobs.

- [ ] **Step 2: Run `just test-fast-tooling`.** Expected: FAIL.

- [ ] **Step 3: Write the workflow**

It runs on pull requests and on pushes to `main`, with `permissions: contents: read`. A newer push to the same pull request cancels the older run. Runner: `ubuntu-24.04`.

| Job | Runs when | Does |
|---|---|---|
| `changes` | Always | Full checkout, then `changed_projects.py`. Base is the pull request's base commit, or `github.event.before` on `main` |
| `secrets` | Always | `gitleaks git --redact` over the full history |
| `java`, `agent`, `web`, `tooling` | Its output from `changes` is `true` | `just lint-X test-X` |
| `ci` | Always | Fails if any other job failed or was cancelled; skipped jobs are fine |

| Action | Version | Commit |
|---|---|---|
| actions/checkout | v7.0.1 | `3d3c42e5aac5ba805825da76410c181273ba90b1` |
| actions/setup-java | v6.3.0 | `d1374f8ac74474200d16ef8ecee22c7ae7a51880` |
| gradle/actions/setup-gradle | v6.5.0 | `e8fca55a592a1b6a1217db26eec54c8faaf5aceb` |
| astral-sh/setup-uv | v10.4.2 | `36300bab3f61b84e19f32b6bd26b7897f3c7e951` |
| pnpm/action-setup | v6.1.1 | `73e46992e05b19abd31f2f3c20e0e7370d762115` |
| actions/setup-node | v7.2.0 | `8fccf151e3ba8038c300f83b40c8fd1e94f9c5ce` |
| extractions/setup-just | v4 | `53165ef7e734c5c07cb06b3c8e7b647c5aa16db3` |

`install-gitleaks` downloads `gitleaks_8.30.1_linux_x64.tar.gz`, checks it against SHA-256 `551f6fc83ea457d62a0d98237cbad105af8d557003051f41f3e7ca7b3f2470eb`, and installs it in `/usr/local/bin`. The `tooling` job also needs gitleaks, uv, Node and pnpm, because its tests run the real tools.

- [ ] **Step 4: Write `README.md`:** what Homestock does, current status (Phase 0), required tools, `just setup`, the command table, and links to the design, specs and ADRs.

- [ ] **Step 5: Run everything from a clean copy**

Run: `git clone . "$TMPDIR/homestock-check" && cd "$TMPDIR/homestock-check" && just setup && just lint && just test`
Expected: exit code 0.

- [ ] **Step 6: Commit** `ci: add checks for changed projects and readme`

---

## Finish

These steps come after the final review and publish the repository, so each one needs the owner's go-ahead.

- [ ] Run `prepare-pr`. This is also its first real use.
- [ ] The owner signs in with `gh auth login`.
- [ ] Scan the whole history once more: `gitleaks git --redact`. Expected: no leaks found.
- [ ] Create the public repository `homestock` and push `main`, then the branch.
- [ ] Open the pull request with the draft. Expected: the job `ci` passes.
- [ ] Protect `main`: changes only through pull requests, the `ci` check is required, no force pushes.
- [ ] The owner reviews the pull request, asks for changes where needed, and merges.

**Done when:** `just lint` and `just test` pass locally and in CI, the hook tests pass, and the pull request was drafted with `prepare-pr`.
