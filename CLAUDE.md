# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Formula 1 Chatter is an F1 prediction platform where users predict race podiums, fastest laps, and driver of the day, then compete on a season-long leaderboard. It supports both main races and sprint races.

## Tech Stack

- **Backend:** Kotlin + Spring Boot 3 (JVM 17), JPA/Hibernate, PostgreSQL
- **Frontend:** React 19 + TypeScript, Vite, Tailwind CSS, React Query
- **Auth:** Facebook OAuth2 → JWT tokens stored in localStorage
- **External APIs:** Jolpica (F1 race data), OpenF1 (driver photos)
- **Deployment:** Backend on Render, frontend on Vercel
- Always check for TypeScript strict-mode/null-safety issues after frontend edits. Always verify correct data path expressions by reading the actual data model files first.

## Build & Run Commands

### Full Stack (from root)
```bash
npm run dev          # starts backend + frontend concurrently
```

### Backend (from `backend/`)
```bash
./gradlew bootRun                    # run with dev profile (H2 in-memory DB)
./gradlew bootRun --args='--spring.profiles.active=postgres'  # run with PostgreSQL
./gradlew build                      # compile + run all tests
./gradlew test                       # run tests only
./gradlew test --tests "*.PredictionServiceTest"  # run a single test class
./gradlew test --tests "*.PredictionServiceTest.testMethodName"  # single test method
./gradlew compileKotlin              # quick compilation check
./gradlew jacocoTestReport           # test coverage → build/reports/jacoco/
./gradlew detektAll                  # static analysis with type resolution
./gradlew detektFormat               # auto-fix the formatting rules detekt can fix
```

### Frontend (from `frontend/`)
```bash
npm run dev              # Vite dev server on :5173 (proxies /api → :8090)
npm run build            # tsc + vite build
npm run lint             # ESLint
npm run format           # Prettier, rewrite files
npm run format:check     # Prettier, verify only (what CI runs)
npx playwright install   # required once, and again after @playwright/test updates
npx playwright test      # run all E2E tests
npx playwright test tests/auth.spec.ts              # single test file
npx playwright test --headed                         # run with browser visible
npx playwright test --project=chromium               # single browser
```

### Database
```bash
docker compose up -d     # PostgreSQL on :5433, pgAdmin on :5050
```

## Architecture

### Request Flow
Frontend (React SPA) → Axios client with JWT interceptor → Spring Boot REST API (`/api/**` context path) → Service layer → JPA Repositories → PostgreSQL

### Backend Layers (`backend/src/main/kotlin/com/f1chatter/backend/`)
- **controller/** — REST endpoints. Return `ResponseEntity<T>`. No business logic here.
- **service/** — Business logic, scoring, external API integration, scheduled data sync jobs.
- **repository/** — Spring Data JPA interfaces with custom query methods.
- **model/** — JPA entities: `User`, `Race`, `Prediction`, `Driver`, `Constructor`, `SprintRace`, `SprintPrediction`, `ApiCache`.
- **dto/** — Data transfer objects (e.g., `UserDto` with `isAdmin` flag). Always use DTOs in controller responses, never expose entities directly.
- **config/** — `SecurityConfig` (CORS, endpoint auth rules, OAuth2), `JwtAuthenticationFilter`, `JwtService`.

### Frontend Layers (`frontend/src/`)
- **api/client.ts** — Axios instance, all API functions, and TypeScript interfaces for API types. This is the single source of truth for API communication.
- **contexts/** — `AuthContext` (user state, login/logout), `LanguageContext` (i18n).
- **pages/** — Route-level components. Routing is defined in `App.tsx`.
- **components/** — Reusable UI split into `common/`, `prediction/`, `race/`, `onboarding/`.

### Spring Profiles
| Profile | Database | Use case |
|---------|----------|----------|
| `dev` (default) | H2 in-memory | Quick local dev without Docker |
| `postgres` | PostgreSQL :5433 | Local dev with persistent data |
| `render` | Render PostgreSQL | Production |

### Auth Flow

Two ways in, one session format. Both end with a JWT in localStorage.

**Email + password** (`EmailAuthController` → `EmailAuthService`)

Two rules govern the whole flow:
- A chosen password is parked in `User.pendingPasswordHash` and only promoted to
  `User.passwordHash` when the verification link is followed. Registering with
  an address that already belongs to a Facebook account therefore *links* the
  two rather than taking one over.
- No endpoint reveals whether an address is registered. `/auth/register`,
  `/auth/forgot-password` and `/auth/resend-verification` all answer with the
  same message either way; the difference only ever shows inside the mailbox.

One-time links (`AuthToken`) are stored as a SHA-256 hash, expire (24h for
verification, 1h for reset), work once, and are purged daily. They travel in the
URL *fragment*, never the query string. `AuthRateLimiter` throttles sign-in
attempts and outgoing mail per address — never per IP, so no IP addresses are
collected.

Mail goes out through `MailService`, which falls back to logging the link when
`spring.mail.host` is unset. That is what local development and CI use; no SMTP
server needed.

**Facebook OAuth2**
1. Frontend redirects to `/api/oauth2/authorization/facebook`
2. Spring OAuth2 handles Facebook handshake
3. `AuthController.oauthCallback()` creates/updates user, generates JWT
4. Redirects to frontend with `?token=...&user=...` query params
5. `AuthContext` stores token in localStorage, cleans URL
6. Axios interceptor attaches `Authorization: Bearer {token}` to all requests
7. `JwtAuthenticationFilter` validates JWT on each backend request

### Schema changes
Hibernate runs with `ddl-auto=update` on every profile, which only ever *adds*.
It cannot relax a `NOT NULL`, and adding a `NOT NULL` column to a table that
already holds rows fails outright. A change of that kind needs a hand-run script
in `backend/db/`, applied to the production database before the deploy — see
`backend/db/2026-12-24-email-auth.sql` for the shape to follow.

### Prediction Privacy
Predictions are private until nobody can still submit or change one. `PredictionService.arePredictionsRevealed()` is the single rule: a race is revealed once it is completed or its prediction window has closed (5 minutes before the start). Endpoints returning the whole field throw `PredictionsNotRevealedException` → 403 before that point, and `/predictions/user/{id}/...` returns 403 unless the id is the caller's own.

### Seasons
`F1SeasonUtils.getCurrentSeason()` is the calendar year and is for the *sync* side only — it answers "which season should we fetch?". Read paths use `SeasonResolver.displaySeason()`, which falls back to the latest season holding data. Without that, the app empties out on 1 January, before the new calendar is published.

### Scoring System
- 5 pts: correct 1st place
- 3 pts: correct 2nd place
- 1 pt: correct 3rd place
- 1 pt: correct fastest lap
- 1 pt: correct driver of the day
- Sprint predictions: 1st/2nd/3rd only (no fastest lap or DOTD)

### Background Jobs (DataSyncService)
Scheduled with `@Scheduled` cron expressions. Syncs races weekly, drivers weekly, processes completed races hourly on Sundays, checks for new season daily.

### Prediction Reminders
`PredictionReminderService` sweeps every 15 minutes and mails anyone who has
*not* predicted yet when a deadline falls inside the lead-time window
(`app.reminder.lead-time-hours`, 3 by default). It asks "is the deadline close?"
rather than "is it exactly three hours away" on purpose: the backend sleeps on
Render's free tier, so a late reminder beats none. A `SentReminder` row per
(user, race) is what stops a second mail — written *before* the send, and
committed on its own, which is why the sweep is deliberately not
`@Transactional`.

Unsubscribing works two ways: the switch on the profile page
(`/users/me/preferences`) and a `REMINDER_UNSUBSCRIBE` token in every mail.
That token only ever switches mail *off*, lives much longer than a sign-in
link, and does not invalidate the one from the previous mail. The link opens a
page with a button rather than acting on load — mail scanners follow links, and
a GET that changed a setting would unsubscribe the reader for them.

Sprint reminders are written but switched off (`app.reminder.sprint-enabled`)
until the sprint form on the prediction page actually submits; today it is a
stub.

### External API Rate Limiting
Jolpica API: 3 req/sec with retries. OpenF1 API: 500ms delay between drivers, stops after 2 consecutive errors. Responses are cached in `ApiCache` table.

## Workflow

- Before starting implementation, ask clarifying questions about the user's preferred approach rather than diving into lengthy analysis/planning. If the user suggests a specific approach, follow it.
- When making git operations, NEVER use `git reset --hard` without explicitly warning about uncommitted changes first. Always run `git stash` before any destructive git operation.

## Git Workflow

- **Never commit directly to `main`.** Always create a branch first.
- Branch names are **always entirely lowercase**, in the form `<prefix>/<kebab-case-description>`:
  - `story/` — new functionality
  - `bugfix/` — fixing broken behaviour
  - `chore/` — maintenance, dependencies, refactors, renames, tooling
  - `hotfix/` — urgent fixes that must reach production immediately
- Orca names its worktree branches `<GitHubUser>/<Worktree-Name>`, which does **not** follow this.
  Rename with `git branch -m <new-name>` at the start of the task — before the first push, it costs
  nothing.
- Use `/branch` skill to create and switch to a new branch.
- When work is done, commit on the branch and create a PR to `main`.
- Load `.env` before starting dev: `export $(cat .env | xargs) && npm run dev`
- **After creating a PR**, suggest reviewing the PR with `/review-pr` — do NOT suggest merging directly.

## Testing

- Always ensure ALL tests pass before considering a task complete, including pre-existing test failures. Run the full test suite and fix any failures, not just tests related to the current change.
- When fixing tests, do NOT create new test classes if existing test classes already cover the same service/component. Add tests to the existing class and follow its patterns.

## Code Quality Gates

Every PR must have all CI jobs green before it can merge. The jobs run in parallel:
Backend CI → *Build & Test* and *Detekt*; Frontend CI → *Lint*, *Build* and *E2E*.

- **Detekt** (`backend/detekt.yml`) runs with type resolution over main and test sources.
  `backend/detekt-test.yml` layers a few documented test-only overrides on top. The config
  only records deviations from detekt's defaults, and **every deviation needs a comment
  saying why** — otherwise we are just silencing the tool. Prefer fixing the code, or a
  narrow `@Suppress` with a reason, over loosening a rule project-wide.
- `./gradlew detektFormat` fixes the mechanical findings (indentation, import order,
  trailing space). Run it before reaching for a suppression.
- **Prettier** owns frontend formatting; `eslint-config-prettier` is applied last in
  `eslint.config.js` so ESLint never fights it. Run `npm run format` after frontend edits.

## UI & Styling

- When working on UI/styling tasks, implement the change, then describe what it looks like and ask for user feedback before committing. Expect 2-3 iteration rounds for visual work.

## Key Conventions

- Backend server runs on port **8090** with context path `/api` (so endpoints are like `localhost:8090/api/races`)
- Vite dev server proxies `/api` requests to `localhost:8090` — frontend code uses relative paths like `/races/next`
- Use `Map<String, Any>` for mixed-type JSON response maps in Kotlin; convert numbers with `.toString()` when mixing with strings
- Backend tests use H2 in-memory database with JUnit 5 + MockK/Mockito. Use `@MockitoBean`, not the deprecated `@MockBean`.
- Frontend E2E tests use Playwright against `localhost:5173`

### Writing E2E tests
Import `test` from `./fixtures/test`, never from `@playwright/test`. The shared fixture stubs the API by pathname and **fails a test on any endpoint nothing stubbed**, so the suite needs no backend and no database. When a page starts calling a new endpoint, seed it in `tests/fixtures/test.ts` or stub it in the test with `api.stub()`. Use `loginAs(user)` for authenticated cases.

Do not weaken an assertion to make a test pass. This suite previously went green with no backend running at all — every call failed, every page rendered its error state, and nothing was actually verified. The strict fixture exists to make that impossible.
