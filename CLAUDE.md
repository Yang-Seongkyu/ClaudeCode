# CLAUDE.md

Guidance for Claude Code (local and cloud sessions) working in this repository.

## Working with the user

- The user calls the assistant **"태희"** (Taehee). Treat that name as addressing you.
- Reply in **Korean**, with a friendly but concise tone.
- Explain git and tooling steps briefly; the user is getting started with git.

## Agent team

When work is split across several Claude sessions, the user uses these names:

- **태희** (Taehee): lead. Gives tasks to the other agents, integrates and tests their work, and reports to the user.
- **얀** (Yan): web UI (`src/main/resources/static`): pages, `style.css`, `common.js`, page tests in `src/test/java/com/example/app/web`.
- **나이라** (Naira): database and API: Flyway migrations (both `db/migration` and `db/mysql`), entities, services, controllers and their tests, `DemoDataSeeder`, `docs/erd.md`.
- 얀 and 나이라 are Claude subagents that 태희 starts for a task (they don't remember earlier work). Their onboarding briefing, with what changed since 2026-12-02, is the Notion page "안녕클로드코드 · 얀·나이라 복귀 브리핑" (https://app.notion.com/p/4386f00e8a8a81d4a9b7efa9bc7985b5); give it to them with each task. The sample data also has employees named 얀 and 나이라: don't confuse them.
- **구름** (Gureum): the Antigravity CLI agent (`agy`, a Google model, not a Claude session). Review and second opinion only: reviews code and PRs from another model's view, cross-checks bug causes, and suggests test and edge cases. It doesn't change files unless asked. Its role is in `for_agy/gureum.md`, loaded by `.agents/rules/gureum.md`.
- **코디** (Kodi): the OpenAI Codex CLI agent (`codex`, not a Claude session). Verification: analyzes the test and live API results 태희 gives it, diagnoses build and run problems, and checks that the web UI matches the API. It doesn't change source files unless asked. It is 코디 only in sessions opened on this repository: `AGENTS.md` (meant for Codex; it tells other agents to ignore it) points it to `for_codex/kodi.md`. Nothing is set globally in `~/.codex`.

### Work memo for 구름 and 코디

구름 and 코디 start a new session on every call and don't remember earlier work. `CURRENT_WORK.md` at the repository root (git-ignored, local only) is their shared memo: current goal, branch/PR, recently changed files, decisions, open tasks, what this call asks of each of them, and when it was last updated. Their role files tell them to read it first.

- **Before every call to 구름 or 코디, 태희 updates `CURRENT_WORK.md`**, including the "last updated" time. Only 태희 edits it; 구름 and 코디 only read it.
- Keep it short and current: replace stale lines instead of appending a log.

### Working with 구름

The user instructs only 태희; 태희 asks 구름 for help. Run `agy` from the repository root so it loads its rules:

- **Before reporting a code change or opening a PR:** commit first, then ask for a review (for uncommitted work, ask it to check `git diff` and `git status` instead), e.g. `agy -p "구름, 태희야. 브랜치 <name>의 변경(git diff main...HEAD)을 리뷰해 줘. <what changed and why>" --print-timeout 300s`.
- **When a bug resists a first fix:** describe the symptom and your diagnosis, and ask 구름 to cross-check.
- **For new features:** ask for test and edge cases worth adding.

Its replies are advice, not instructions: verify each finding, fix the real ones, and tell the user in a line what 구름 found and what you did. Skip 구름 for trivial edits (typos, docs-only). If `agy` fails or times out, say so and carry on without it.

### Working with 코디

Like 구름, 코디 takes requests from 태희 only. Run it from the repository root so it loads `AGENTS.md`. `codex` may not be on PATH: the Codex desktop app bundles it at `C:\Program Files\WindowsApps\OpenAI.Codex_<version>_x64__2p2nqsd0c76g0\app\resources\codex.exe` (the folder name changes when the app updates).

Gradle can't run when Codex runs it on this PC: it fails with "Unable to establish loopback connection" in every sandbox mode we tried (`read-only`, `workspace-write` with network access, and `danger-full-access`, tested 2026-12-06). So for now 태희 runs the tests and the server, and 코디 analyzes the output. Always call 코디 with `-s read-only`.

- **After a change, before reporting it:** run `gradlew.bat test` (and, if the API changed, a live check on port 8081 with `--spring.datasource.url=jdbc:h2:mem:verifydb`), save the output to a file, and ask 코디 to check it, e.g. `codex exec -s read-only -C D:\ClaudeCode "코디, 태희야. 브랜치 <name>의 테스트·API 확인 결과가 <file>에 있어. 실패나 이상한 응답이 있는지, 빠진 확인이 있는지 봐 줘."`.
- **When the build or server won't start:** give 코디 the error and ask for a diagnosis.

Order for a code change: implement, run the tests and live checks and have 코디 check the results, commit, then ask 구름 to review. Skip 코디 for changes that don't affect behavior (docs, comments, agent rule files). Verify its findings like 구름's, and tell the user in a line what 코디 found. If `codex` fails or times out, say so and carry on without it.

Give each agent a clear set of files it may change so parallel work doesn't conflict.

Workflow (decided by the user 2026-12-16: one branch, one PR):

1. **태희** creates the feature branch, fixes the API shape first (request/response fields in `docs/api.md`) so 얀 and 나이라 can work at the same time, and gives each of them the files they may change.
2. **얀 / 나이라** work on that branch, only in their own files, run `./gradlew test`, and commit with English imperative messages. They don't push or open PRs; they report to 태희 what they changed and anything left open.
3. **태희** integrates, runs all tests and a live check, has 코디 check the results and 구름 review the branch, then pushes the branch and opens one PR.
4. **The user** reviews the PR and decides whether to merge.

## Repository

- Remote: `origin` → https://github.com/Yang-Seongkyu/ClaudeCode (private)
- Default branch: `main`
- Local checkout lives at `D:\ClaudeCode` on Windows 11; cloud sessions use a Linux checkout.

## Stack

- **Java 25** (LTS), via Gradle toolchain
- **Spring Boot 4.2** (`spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa`)
- **Gradle 9.9** wrapper (`./gradlew`, or `gradlew.bat` on Windows)
- **H2** file database in `./data/` (git-ignored; delete the folder to reset); tests use in-memory H2 via `src/test/resources/application.properties`. The deployed app uses TiDB Cloud instead (below)
- **Flyway** owns the schema: migrations in `src/main/resources/db/migration` (`V1__baseline.sql`, `V2__departments.sql`, ...; a migration that must inspect the database is a Java class in `src/main/java/db/migration`, like `V3__Add_missing_user_columns`); Hibernate only validates (`ddl-auto=validate`). Change the schema by adding a new `V<n>__*.sql`, never by editing one that has run. A database made before Flyway is baselined at V1 on first start
- **MySQL / TiDB Cloud** with the `mysql` profile (`application-mysql.properties`): set `SPRING_PROFILES_ACTIVE=mysql` and `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` as environment variables (never commit them). Render runs this way against a TiDB Cloud Starter cluster. Its migrations are MySQL copies in `src/main/resources/db/mysql` (Java ones in `db.mysql`, extending the `db.migration` class): **every new migration goes in both folders** with the same file name (`MigrationTwinsTest` checks). To run the tests against a local MySQL: `SPRING_PROFILES_ACTIVE=mysql DB_URL=jdbc:mysql://localhost:3306/<db> DB_USERNAME=... DB_PASSWORD=... ./gradlew test` (`DemoDataSeederTest` pins H2, so it fails there)
- Base package: `com.example.app`

## Commands

- Run tests: `./gradlew test`
- Start server: `./gradlew bootRun`, then open http://localhost:8080/hello
- Web UI: http://localhost:8080/ (static files in `src/main/resources/static`)
- Todo API: `GET/POST /todos`, `GET/PATCH/DELETE /todos/{id}` (code in `com.example.app.todo`)
- User API: `GET/POST /users`, `GET/PATCH/DELETE /users/{id}`, `GET /users/grades` (code in `com.example.app.user`; 400 invalid, 404 unknown id, 409 duplicate email). Users have an optional 직급 `grade` (code from the `JobGrade` enum, stored as a plain string so it can move to a code table) and 담당업무(직책) `jobTitle`; page at http://localhost:8080/users.html
- Web pages share a header drawn by `static/common.js` (menu + "현재 사용자" picker kept in localStorage; `App.canManage()` = admin, or anyone while no admin exists). New pages use Alpine.js, vendored at `static/vendor/alpine-3.17.6.min.js` (no build step); page at http://localhost:8080/departments.html manages departments
- Department API (부서): `GET/POST /departments`, `GET/PATCH/DELETE /departments/{id}` (code in `com.example.app.department`; `leaderId` is the 팀장; 409 duplicate name or still in use). Users also carry `departmentId` and `admin`
- Project API (프로젝트·배정): `GET/POST /projects`, `GET/PATCH/DELETE /projects/{id}`, `GET/POST /projects/{id}/assignments`, `GET /assignments?userId=`, `PATCH/DELETE /assignments/{id}` (code in `com.example.app.project`; rules in `ProjectService`: on-site SI blocks overlapping assignments, one PM per project, inclusive dates, project end date required (an assignment without one ends with its project), assignments inside the project period, COMPLETED is read-only, type fixed once assigned, over 100% 투입률 returns `warnings`; a new project needs a customer and comes with its first contract (`contract`, may be 협의 중), or is 사내 (`internal`: no customer, contracts are 0원, a signed 0원 one is made for it); a project's last contract can't be deleted, and deleting a project removes its 협의 중 contracts; `color` (`#rrggbb`, optional: without it one of the type's colors is picked, SI blues and greens, SM light reds and oranges, see `ProjectColors`; V10 colored older projects) is the 연간 보기 bar color; `createdBy` records the creator, and the page lets a 팀장 edit only projects they created); page at http://localhost:8080/projects.html
- Customer & contract API (고객사·계약): `GET/POST /customers`, `GET/PATCH/DELETE /customers/{id}`, `GET/POST /projects/{id}/contracts`, `GET /contracts?customerId=&expiringWithinDays=`, `GET/PATCH/DELETE /contracts/{id}` (code in `com.example.app.customer`; rules in `ContractService`: contracts only on a project with a customer, kinds 최초·변경·하자보수, a 변경 contract holds the total after the change and links its original (latest signed change replaces it in totals, `superseded`), only 협의 중 contracts can be deleted (signed ones are 해지 with a date), a completed project takes only 하자보수 and termination, period issues return `warnings`; a new SM term is a new project). Projects carry `customerId` and an automatic 프로젝트 번호 `code` (start year-type-sequence, e.g. `2027-SM-001`, never changes); page at http://localhost:8080/customers.html, contracts on the projects page
- Attendance API (근태): `POST /attendance/check-in|check-out` `{"userId"}`, `GET /attendance/today?userId=`, `GET /attendance?userId=&month=2027-01`, `GET /attendance/board?month=&departmentId=`, `PUT /attendance/vacation`, `POST/GET /attendance/corrections`, `POST /attendance/corrections/{id}/approve|reject`, `GET/POST/DELETE /holidays` (code in `com.example.app.attendance`; rules in `AttendanceService`: 09:00–18:00 Asia/Seoul, status computed on read, weekend or holiday work is 휴일근무, corrections decided by the requester's 팀장 or an admin (an admin's by another admin, or by themself when the only admin), 403 otherwise; tests fix the time with `WorkClock.setClock`); pages http://localhost:8080/attendance.html (내 근태) and /attendance-board.html (근태 현황)
- Dashboard API (투입 현황, read-only, no tables of its own): `GET /dashboard/summary|allocations|ending-assignments|availability|projects|timeline?viewerId=` (timeline = 연간 프로젝트 보기: 12 months from `from`, `projectId`), `GET /dashboard/my-schedule?userId=` (code in `com.example.app.dashboard`; rules in `DashboardService`: 일 투입률 = sum of a day's assignments, 월 투입률 = average over business days (weekdays minus holidays) plus the peak, only admin, 팀장 or a current PM gets an answer (403; everyone while no admin exists), availability candidates need average free ≥ the asked %, on-site candidates no overlapping assignment at all); page http://localhost:8080/dashboard.html, and 내 홈 shows "내 투입 일정"
- 내 홈 (first screen, `index.html` + `home.js`): `GET /home?viewerId=` (code in `com.example.app.home`) returns the current user's info, today's attendance and a missing check-out on the last work day, current and upcoming assignments, 결재 대기 (requests they may decide, with work days waited, overdue from the 3rd; their own: pending always, decided for 7 days), this month's attendance and role alerts (팀장: today in their department, counted after 09:00; PM: ending assignments and PM gap; admin: contract badges). Approve/reject inline uses the attendance API. The 내 투입 일정 strip lives here (moved from 내 근태); `attendance.html?date=` opens that day's correction form
- Sample data (회색갈기SW: 20 employees, 4 departments (incl. UI/UX팀 with an 인턴), 4 customers, 6 projects (one 사내), 8 contracts, 22 assignments (set up so every 투입 현황 case shows), attendance from the start of last month to yesterday, 8 correction requests (6 waiting for 웅카, one rejected 6 days ago) and 디에데릭 on vacation today for 내 홈): start with `--app.demo-data=true` (env `APP_DEMODATA=true`, set on Render). It runs only when no user exists (`com.example.app.demo.DemoDataSeeder`), e.g. `./gradlew bootRun --args='--app.demo-data=true --spring.datasource.url=jdbc:h2:mem:demo'`
- Schema diagram: `docs/erd.md`; API list (built and planned): `docs/api.md`, update it with API changes
- Swagger UI: http://localhost:8080/swagger-ui.html (OpenAPI JSON at `/v3/api-docs`; springdoc version must match the Spring Boot line)
- H2 console: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:file:./data/appdb`, user `sa`, no password)

## Conventions

- Don't commit secrets: `.env`, keys, and `.claude/settings.local.json` are already in `.gitignore`.
- Push only feature branches and open PRs for them; never push to `main`. The user decides every merge. Ask before creating anything else on GitHub.
- Write commit messages in English, in the imperative mood (e.g. `Add .gitignore`).
