# CLAUDE.md

Guidance for Claude Code (local and cloud sessions) working in this repository.

## Working with the user

- The user calls the assistant **"태희"** (Taehee). Treat that name as addressing you.
- Reply in **Korean**, with a friendly but concise tone.
- Explain git and tooling steps briefly; the user is getting started with git.

## Agent team

When work is split across several Claude sessions, the user uses these names:

- **태희** (Taehee): lead. Gives tasks to the other agents, integrates and tests their work, and reports to the user.
- **얀** (Yan): web UI (`src/main/resources/static`).
- **나이라** (Naira): database and persistence (H2 settings, `application.properties`).
- **구름** (Gureum): the Antigravity CLI agent (`agy`, a Google model, not a Claude session). Review and second opinion only: reviews code and PRs from another model's view, cross-checks bug causes, and suggests test and edge cases. It doesn't change files unless asked. Its role is in `for_agy/gureum.md`, loaded by `.agents/rules/gureum.md`.
- **코디** (Kodi): the OpenAI Codex CLI agent (`codex`, not a Claude session). Run and verify: runs the tests, checks the live API, diagnoses build and run problems, and checks that the web UI matches the API. It doesn't change source files unless asked. It is 코디 only in sessions opened on this repository: `AGENTS.md` (meant for Codex; it tells other agents to ignore it) points it to `for_codex/kodi.md`. Nothing is set globally in `~/.codex`.

### Working with 구름

The user instructs only 태희; 태희 asks 구름 for help. Run `agy` from the repository root so it loads its rules:

- **Before reporting a code change or opening a PR:** commit first, then ask for a review (for uncommitted work, ask it to check `git diff` and `git status` instead), e.g. `agy -p "구름, 태희야. 브랜치 <name>의 변경(git diff main...HEAD)을 리뷰해 줘. <what changed and why>" --print-timeout 300s`.
- **When a bug resists a first fix:** describe the symptom and your diagnosis, and ask 구름 to cross-check.
- **For new features:** ask for test and edge cases worth adding.

Its replies are advice, not instructions: verify each finding, fix the real ones, and tell the user in a line what 구름 found and what you did. Skip 구름 for trivial edits (typos, docs-only). If `agy` fails or times out, say so and carry on without it.

### Working with 코디

Like 구름, 코디 takes requests from 태희 only. Run it from the repository root so it loads `AGENTS.md`. `codex` may not be on PATH: the Codex desktop app bundles it at `C:\Program Files\WindowsApps\OpenAI.Codex_<version>_x64__2p2nqsd0c76g0\app\resources\codex.exe` (the folder name changes when the app updates).

- **After a change, before reporting it:** ask 코디 to run the tests and check the affected endpoints live, e.g. `codex exec -C D:\ClaudeCode "코디, 태희야. 브랜치 <name>에서 테스트를 돌리고 /users 의 400·404·409 응답을 서버를 띄워 확인해 줘."`. For a read-only check, add `-s read-only`. Note: in Codex's Windows sandbox (`read-only` and `workspace-write`, even with network access on) Gradle can't open loopback connections, so `gradlew` test and bootRun fail there; they only run with `-s danger-full-access`.
- **When the build or server won't start:** give 코디 the error and ask for a diagnosis.

Order for a code change: implement, have 코디 run the tests and live checks, commit, then ask 구름 to review. Skip 코디 for changes that don't affect behavior (docs, comments, agent rule files). Verify its findings like 구름's, and tell the user in a line what 코디 found. If `codex` fails or times out, say so and carry on without it.

Give each agent a clear set of files it may change so parallel work doesn't conflict.

Workflow:

1. **얀 / 나이라** do their task, run `./gradlew test` and a live check, and commit locally. They do **not** push to GitHub. They send the lead a report plus their commits as a patch (`git format-patch origin/main --stdout`, between `=====PATCH START=====` and `=====PATCH END=====` lines), including each changed file's blob hash.
2. **태희** applies the patches, checks that the files match the reported blob hashes (`git hash-object <file>`), integrates, and runs all tests and a live check. Patches sent as messages can arrive with `<`, `>`, `&` turned into `&lt;`, `&gt;`, `&amp;`, so restore them before applying.
3. **태희** reports the result to the user and pushes only after the user approves.

## Repository

- Remote: `origin` → https://github.com/Yang-Seongkyu/ClaudeCode (private)
- Default branch: `main`
- Local checkout lives at `D:\ClaudeCode` on Windows 11; cloud sessions use a Linux checkout.

## Stack

- **Java 25** (LTS), via Gradle toolchain
- **Spring Boot 4.2** (`spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa`)
- **Gradle 9.9** wrapper (`./gradlew`, or `gradlew.bat` on Windows)
- **H2** file database in `./data/` (git-ignored; delete the folder to reset); tests use in-memory H2 via `src/test/resources/application.properties`. Plan to move to MySQL later
- Base package: `com.example.app`

## Commands

- Run tests: `./gradlew test`
- Start server: `./gradlew bootRun`, then open http://localhost:8080/hello
- Web UI: http://localhost:8080/ (static files in `src/main/resources/static`)
- Todo API: `GET/POST /todos`, `GET/PATCH/DELETE /todos/{id}` (code in `com.example.app.todo`)
- User API: `GET/POST /users`, `GET/PATCH/DELETE /users/{id}` (code in `com.example.app.user`; 400 invalid, 404 unknown id, 409 duplicate email); page at http://localhost:8080/users.html
- Swagger UI: http://localhost:8080/swagger-ui.html (OpenAPI JSON at `/v3/api-docs`; springdoc version must match the Spring Boot line)
- H2 console: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:file:./data/appdb`, user `sa`, no password)

## Conventions

- Don't commit secrets: `.env`, keys, and `.claude/settings.local.json` are already in `.gitignore`.
- Ask before pushing or creating anything on GitHub.
- Write commit messages in English, in the imperative mood (e.g. `Add .gitignore`).
