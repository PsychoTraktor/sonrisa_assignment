
# AI collaboration log

This is a running, append-only journal of how AI assistance was used on this
assignment: what was asked, what the AI proposed, what the human decided, and
what was changed or rejected along the way. It exists so a reviewer can see the
process behind the deliverable, not just the final result. New entries go at the
bottom, most recent last.

---

## 2026-11-30 — Setup

**Asked:** Set up working conventions before any design/code: a `CLAUDE.md`
encoding phase discipline (scope → plan → tasks → implement), numbered docs in
`/docs`, this AI log with its format, a `docs/ai-sessions/` folder for exported
transcripts, small per-task commits, and a hard gate to ask before adding any
new dependency or external service.

**Proposed:** Created `CLAUDE.md` with those five rules plus the brief quoted
verbatim for reference; created this file (`docs/ai-log.md`) with its intro;
created `docs/ai-sessions/` (via `.gitkeep`, since git doesn't track empty
directories).

**Decided:** Accepted as proposed, no changes requested.

**Changed/rejected:** None.

---

## 2026-11-30 — Phase: Scope

**Asked:** Write `docs/01-scope.md` — a 3–5 sentence problem understanding,
ambiguities/open questions each with a fallback assumption, three scope options
(Minimal/Balanced/Extended) with concrete free event-source APIs, channels,
admin features, effort, and risks per option, a recommendation, and a
"deliberately out of scope" list. No code or detailed plan.

**Proposed:** `docs/01-scope.md` with the problem framed as three loosely
coupled pieces (ingestion, rule/subscription model, pluggable delivery) plus an
admin surface; 10 ambiguities each with a stated fallback assumption; three
scope options naming concrete sources (USGS Earthquake feed; Alpha
Vantage/Finnhub for markets; NewsAPI/GDELT for news) and channels (email, Slack
incoming webhook, plus a stub channel to prove extensibility); a recommendation
for Option B (Balanced); and an out-of-scope list.

**Decided:** Chose **Option A (Minimal)** — overriding the AI's recommendation
of B — via a direct question about which option to build the plan around.

**Changed/rejected:** Rejected the recommendation (B) in favor of the smaller
option (A): one live event source, one channel end-to-end, bare-bones admin
list. The AI's stated risk for A (thin demonstration of channel flexibility and
admin depth) stands and is carried into the Phase 2 plan as an open flag rather
than silently dropped.

---

## 2026-11-30 — Phase: Plan

**Asked:** Based on the Option A scope decision, write `docs/02-plan.md`
covering: tech stack with justification and alternatives on close calls;
architecture overview with a Mermaid diagram (ingestion → normalization →
matching → dispatch → delivery tracking); data model (users, alert rules,
events, notifications, channel configs, delivery attempts); the channel
abstraction (contract, registration, steps to add a new channel); the same
pluggable design for event sources; reliability (dedup, retries, rate
limiting, failure handling, provider-down behavior); admin view scope;
security basics (secrets, auth, webhook/API key handling); testing strategy;
and ADR-style entries for key decisions. Flag uncertainties; no code; wait for
review.

**Proposed:** `docs/02-plan.md` — Node.js/TypeScript + Express + SQLite
(`better-sqlite3`) + an in-process interval poller, with Python/FastAPI and
Prisma flagged as close-call alternatives; a `NotificationChannel` and
`EventSource` interface pair with simple registries as the extensibility
mechanism; a 6-entity data model; Option-A-scoped reliability (per-event
dedup, log-and-record failure handling, explicitly no retry queue yet);
read-only admin view (users, alert rules, plus delivery/attempt history as a
cheap stretch since the data model already captures it); env-var secrets with
redaction in admin output and a seeded-token auth stand-in; a three-tier test
strategy (unit / integration against temp SQLite / mocked-external HTTP); and
5 ADR entries. Flagged two open decisions for human review: (1) Node/TS vs
Python/FastAPI, (2) which single channel (email or Slack) to actually wire
end-to-end under Option A, recommending Slack for lowest reviewer friction.

**Decided:** Pending — awaiting review of the plan and the two flagged
decisions before Phase 3 (Tasks) starts.

**Changed/rejected:** None yet.

---

## 2026-11-30 — Phase: Plan (revision — human-supplied stack)

**Asked:** Review a complete alternative tech stack supplied directly by the
human: Java 21 + Spring Boot + Maven; PostgreSQL + Spring Data JPA + Flyway;
Thymeleaf UI (rule-creation screen + admin screen); Spring Mail + Mailpit for
email; a Slack incoming webhook via Spring `RestClient`; a
`NotificationSender` interface for channel extensibility; JUnit 5 + Spring
Boot Test + Testcontainers + Docker Compose for testing/local setup.

**Proposed:** Reviewed the stack row by row — no blocking concerns; noted it
as a reasonable, more production-shaped upgrade over the AI's original
Node.js/TypeScript proposal (Postgres+Testcontainers removes the DB-server
friction that had motivated SQLite; Testcontainers + a local HTTP stub
together cover what the original plan's flagged "mocked-external library"
need was for, so no new test dependency is required after all). Asked two
clarifying questions: (1) given Mailpit + webhook make both channels cheap,
build both Email and Slack for real now instead of one-real-one-stub? (2) for
the Slack webhook test, WireMock or a plain embedded test server? Then
rewrote `docs/02-plan.md` section by section for the new stack (architecture,
data model, channel/source abstractions, reliability, admin, security,
testing, ADRs all updated to Java/Spring terms; the old tech-stack "close
call" framing and "open items" section removed since both are now resolved),
and appended a dated amendment to `docs/01-scope.md` noting the channel-scope
widening.

**Decided:** Accepted the full stack as supplied (this was the human's own
choice, not an AI recommendation). Chose **both channels real** (not
one-real-one-stub) and a **plain embedded test server** (not WireMock) for
the Slack webhook test, via direct questions.

**Changed/rejected:** Superseded the AI's original Node.js/TypeScript stack
proposal (§1 of the prior plan draft) and its SQLite/Prisma framing entirely,
in favor of the human's Java/Spring/Postgres stack. Also superseded the
original "one channel real, one stubbed" Option A assumption — rejected in
favor of building both channels end-to-end.

---

## 2026-11-30 — Phase: Tasks

**Asked:** Turn `docs/02-plan.md` into `docs/03-tasks.md`: small (~30–90 min),
independently testable tasks delivering vertical slices where possible, each
with ID/title/description/checkable acceptance criteria/dependencies/
files-touched/status checkbox; ordered so one source → one rule → one
channel runs end to end early, then widens; grouped into M1 walking skeleton,
M2 core features, M3 admin view, M4 hardening and docs. No code; wait for
approval.

**Proposed:** 24 tasks (T-01–T-24) across the four milestones. M1 (T-01–T-10)
scaffolds the project, schema, entities, a demo-data seed standing in for the
UI, the USGS source, poller with dedup, matcher, Slack sender, dispatcher,
and a manual end-to-end check against a real Slack webhook — the walking
skeleton. M2 (T-11–T-15) adds the Mailpit email sender, multi-channel
dispatch per user, the real rule-creation UI, the auth stand-in, and
hardened independent per-channel failure handling. M3 (T-16–T-18) adds the
three read-only admin screens (events, delivery outcomes, users/rules with
secret redaction). M4 (T-19–T-24) adds edge-case reliability tests, the
Slack contract tests against a plain embedded server (no WireMock, per
ADR-5), Docker Compose finalization, a security pass, the README/demo
script, and a final AI-log close-out.

**Decided:** Approved implicitly by proceeding straight to implementing T-01
(Phase 4).

**Changed/rejected:** None.

---

## 2026-11-30 — Task: T-01 — Scaffold the Spring Boot project

**Asked:** Implement T-01 per the standard task process: restate, implement
with tests (mocking external APIs), run tests/linter, self-review, tick the
checkbox, log here, commit as "T-01: <title>" — and stop rather than
improvise if anything turned out bigger than expected or the plan looked
wrong.

**Proposed:** Scaffolded the Maven project (Java 21 target, Spring Boot
3.3.5) with the web/data-jpa/thymeleaf/mail/flyway starters, the Postgres
driver, and test dependencies (JUnit 5, Testcontainers, spring-boot-test);
`application.yml` with `local`/`demo`/`test` profiles; `docker-compose.yml`
for Postgres + Mailpit; `AlertsApplication` + a trivial `/health`
`RestController` (chosen over adding Actuator, to avoid an unapproved
dependency); an empty `src/main/resources/db/migration/` ready for T-02's
first migration; a plain unit test for `HealthController`; and initially a
Testcontainers-backed `@SpringBootTest` meant to automate proof of Postgres
connectivity.

**Problem hit:** The Testcontainers-backed test failed in this environment —
Testcontainers' Java Docker client gets an HTTP 400 stub response from
Docker Desktop's `docker_engine` named pipe on this machine (confirmed the
`docker` CLI itself works fine against the same pipe via
`docker --context default ps`; no TCP daemon is exposed as an alternative).
Flagged this as a "stop and tell me" situation per the task instructions
rather than continuing to try Docker Desktop configuration changes
unprompted.

**Decided:** Human chose to drop the automated Testcontainers test for T-01
and verify the Postgres-connectivity criterion manually instead (`docker
compose up` + `mvn spring-boot:run`, confirmed via logs and a successful
`GET /health` → `200 OK`), rather than fixing Docker Desktop settings now or
spending more time investigating workarounds.

**Changed/rejected:** Removed `AlertsApplicationTests.java` (the
Testcontainers context-load test) from T-01's scope. The `testcontainers`
and `spring-boot-testcontainers` dependencies stay in `pom.xml` for T-03,
which already plans a Testcontainers-backed test — **that task is now at
risk of hitting the same blocker**, flagged explicitly in `docs/03-tasks.md`
and here so it isn't a surprise later; resolving the local Docker Desktop
configuration (e.g. exposing the daemon on `tcp://localhost:2375`) is a
prerequisite for T-03 onward's integration tests to run as planned.

---

## 2026-11-30 — Task: T-02 — Core schema via Flyway

**Asked:** Implement T-02 per the standard task process (restate, implement
with tests, run tests/linter, self-review, tick checkbox, log, commit as
"T-02: <title>"; stop rather than improvise if something's bigger than
expected or the plan looks wrong).

**Proposed:** `V1__init.sql` creating the 6 tables from `02-plan.md` §3,
with the `events(source, external_id)` unique constraint for dedup, FK
indexes, and `CHECK` constraints on the two internal status columns
(`notifications.status`, `delivery_attempts.status`).

**Problem hit:** Tried proving it via a standalone Testcontainers test
first (no Spring context, just Flyway + JDBC) — hit the identical Docker
Desktop npipe blocker from T-01's log entry, confirming it's environmental
and not specific to the Spring-context approach. Fell back to the task's
own explicitly-allowed alternative: manual verification via `docker compose
up` + `mvn spring-boot:run` + direct `psql` checks.

**Decided:** No new human decision needed here — T-01's existing decision
(manual verification until the Docker Desktop config is fixed) already
covered this case, so proceeded on that basis rather than re-asking.

**Changed/rejected:** Self-review caught a real defect before commit: the
first draft had `CHECK (channel_type IN ('email','slack'))` on
`channel_configs`, which would force a migration every time a new channel
is added — directly contradicting the plan's §4 extensibility claim ("no
schema migration" for a new channel). Removed the CHECK in favor of an
open-ended `VARCHAR`, validated at the application layer instead; verified
via `psql` that an arbitrary `channel_type` value is now accepted with no
schema change.

---

## 2026-11-30 — Task: T-03 — JPA entities and repositories

**Asked:** Implement T-03 per the standard task process. T-03's own
acceptance criteria require an automated repository save+find test against
real Postgres via Testcontainers, with no "manual verification" alternative
wording (unlike T-02's).

**Problem hit:** Rechecked the Docker Desktop/Testcontainers blocker before
starting — still present, same HTTP 400 on the npipe. Unlike T-01/T-02,
there was no stated fallback for this criterion, and any fix would be
structural (repointing the `test` profile at a manually-managed Postgres
affects every later integration test, not just this one), so asked rather
than silently substituting again.

**Decided:** Given three options — (1) fix Docker Desktop now, (2) repoint
`test` profile at the docker-compose Postgres for a real but
compose-dependent automated test, (3) implement entities/repositories only
this round and defer the test — the human chose **(3)**.

**Proposed:** Implemented all 6 entities (`User`, `AlertRule`,
`ChannelConfig`, `Event`, `Notification`, `DeliveryAttempt`) with Hibernate's
native JSON mapping (`@JdbcTypeCode(SqlTypes.JSON)` on `Map<String, Object>`
fields) for `filters`/`config`/`payload` — no new dependency needed, since
Hibernate 6.5 (bundled with Spring Boot 3.3.5) supports this natively. Added
the 6 matching `JpaRepository` interfaces (no custom query methods yet —
none are needed before a task actually calls for one). Verified mapping
correctness the best way available without Testcontainers: flipped
`spring.jpa.hibernate.ddl-auto` from `none` to `validate` and booted against
real Postgres via `docker compose up` — Hibernate's validator passed with no
errors, confirming structural correctness (columns/types/nullability), but
not save/find *behavior*.

**Changed/rejected:** Self-review caught two real mapping bugs before
anything was run — both would have failed the deferred round-trip test:
(1) `createdAt`-style columns rely on the DB's `DEFAULT now()`, but
Hibernate sends an explicit `NULL` for an unset field, bypassing the
default and violating `NOT NULL` — switched those fields to Hibernate's
`@CreationTimestamp` instead. (2) `@Enumerated(EnumType.STRING)` next to an
auto-applied `@Converter` for the same type is contradictory per the JPA
spec (`@Enumerated` silently wins, converter skipped), which would have
stored uppercase enum names against T-02's lowercase `CHECK` constraints —
removed `@Enumerated`, kept only the converters
(`NotificationStatusConverter`, `DeliveryStatusConverter`).

**Open item carried forward:** The repository save+find round-trip test is
still outstanding — T-03 is marked partially complete in
`docs/03-tasks.md`, not done. It should land once Testcontainers is fixed,
or when a decision is made to repoint `test` at a compose-managed Postgres
instead. This same gap applies to every later integration test the plan
calls for (T-06, T-09, T-11, T-12, T-15, T-19).
