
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

## 2026-11-30 — Task: T-04 — Demo data seed

**Asked:** Implement T-04: a `local`/`demo`-profile seeder creating one
user, one earthquake alert rule, and one Slack channel config, idempotent
across repeated app starts.

**Proposed:** `DemoDataSeeder` (a `CommandLineRunner`, `@Profile({"local",
"demo"})`) that looks up a known demo user by email first — if found, logs
and skips entirely; if not, creates the user, an earthquake `AlertRule`
with a deliberately low `minMagnitude` (1.0, matching T-10's "don't depend
on a real earthquake occurring" criterion), and a Slack `ChannelConfig`.
The webhook URL comes from a `DEMO_SLACK_WEBHOOK_URL` env var
(`demo.slack-webhook-url` in `application.yml`, default empty) with a
placeholder fallback and a logged warning — no real secret is ever
hardcoded, per `CLAUDE.md`. Added `UserRepository.findByEmail` to support
the idempotency check.

**Verified:** `docker compose up` + two separate app starts against real
Postgres: first start seeded and logged it; second start logged "already
seeded, skipping." `psql` confirmed exactly one row in each of `users`,
`alert_rules`, `channel_configs` after both starts, and that the JSON
`filters`/`config` columns round-tripped correctly — incidentally the first
real evidence of T-03's JSON mapping working end-to-end (not a substitute
for T-03's own deferred automated test, but a good sign).

**Decided:** No new human decision needed; implemented as specified.

**Changed/rejected:** None.

---

## 2026-11-30 — Task: T-05 — USGS `EventSource`

**Asked:** Implement T-05: `EventSource` interface + `UsgsEarthquakeSource`,
with `normalize()` unit-tested via a saved fixture (no live network call)
and `poll()` isolated behind an injectable, mockable HTTP client.

**Proposed:** `EventSource<R>` generic interface (`category()`, `poll()`,
`normalize()`, plus a default `fetchNormalizedEvents()` convenience method)
rather than the plan's untyped `RawEvent` sketch, so each source keeps type
safety internally while external callers (T-06's poller) only ever see
`List<Event>`. `UsgsEarthquakeSource implements EventSource<JsonNode>`,
using Spring's `RestClient` against the real USGS FDSN Event Web Service
(`/fdsnws/event/1/query`, time-ranged via `starttime`) — no API key needed.
Two tests: `normalize()` against a saved single-feature fixture
(`usgs-sample-event.json`), and `poll()` against a `RestClient.Builder`
bound to `MockRestServiceServer` with a saved feed fixture
(`usgs-sample-feed.json`) — neither hits the real network. All 3 tests
(2 new + the existing health test) pass.

**Decided:** No new human decision needed; the generic-interface refinement
and the default convenience method were implemented as reasonable,
flagged extensions of the plan's sketch rather than deviations from its
intent (both documented in `docs/03-tasks.md`).

**Changed/rejected:** None.

---

## 2026-11-30 — Task: T-06 — Scheduled poller with dedup

**Asked:** Implement T-06: `@Scheduled` poller calling each `EventSource`,
persisting new events, relying on the DB unique constraint for dedup. The
plan's own acceptance criteria call for a Testcontainers-backed integration
test.

**Problem hit:** Rechecked the Docker Desktop/Testcontainers blocker —
still present. Decided not to re-ask this time (the structural question was
already settled at T-03); applied judgment on the best substitute for this
specific task instead.

**Proposed:** `EventPoller` (`@Scheduled`, `fixedDelayString`), tracking
`lastPolledAt` per source category in-memory (reset on restart by design —
the DB constraint is the real safety net, not this map), defaulting to a
1-day lookback on first poll. Each event save is caught individually for
`DataIntegrityViolationException` — deliberately *not* wrapping the poll
loop in one shared `@Transactional`, since Spring Data JPA's default
per-call transactions mean one constraint violation only rolls back that
one insert, not the whole batch (a shared transaction would have poisoned
every subsequent save in a Postgres transaction once one failed). Added
`@EnableScheduling` and a `Clock` bean to `AlertsApplication` (required for
`@Scheduled` to fire and for the poller to be clock-testable).

**Verified:** Two ways. (1) `EventPollerTest` (mocked `EventRepository`) —
proves a duplicate doesn't stop the batch and one failing source doesn't
block others. (2) A real run: `docker compose up` + app start ingested 276
real USGS events; the app was then **restarted**, resetting the in-memory
lookback state and forcing a full re-poll of the same 1-day window — with
DEBUG logging on, this produced exactly 276 "already ingested, skipping"
log lines and the `events` table still had zero duplicate
`(source, external_id)` pairs, while 2 new real-world events reported in
the meantime were still persisted (278 total). Considered this stronger
evidence than a synthetic Testcontainers fixture would have given, since it
exercises the real constraint against real, uncontrolled data.

**Decided:** No new human decision needed — applied the established
"manual verification when Testcontainers is blocked" pattern directly.

**Changed/rejected:** None.

---

## 2026-11-30 — Task: T-07 — Matcher

**Asked:** Implement T-07: `Matcher` evaluates active `AlertRule`s against
a new `Event` and creates pending `Notification`s. Unit tests for
match/below-threshold/inactive-skip — pure logic, no DB required by the
acceptance criteria.

**Proposed:** Before coding, noticed a real tension: the plan promises "no
change to Matcher" when a new source/category is added (§5), but a naive
per-category `switch` for filter evaluation would have broken that promise
the moment a second category existed. Used the same registry pattern
already established for `NotificationSender`/`EventSource` instead —
`CategoryFilterEvaluator` (interface) + `EarthquakeFilterEvaluator` (the
one implementation today), injected into `Matcher` as
`List<CategoryFilterEvaluator>` indexed by category. Also kept a defensive
`!rule.isActive()` check inside `Matcher` even though the repository query
(`findByCategoryAndActiveTrue`, newly added) should already guarantee it —
makes the "inactive rule is skipped" criterion directly testable as
`Matcher`'s own behavior. `MatcherTest` (mocked repositories, real
`EarthquakeFilterEvaluator`) covers all three required scenarios.

**Verified:** All 8 tests pass (3 new). Since the new repository query
method's derivation isn't exercised by a mocked unit test, also booted the
app against real Postgres via `docker compose up` to confirm Spring Data
resolves `findByCategoryAndActiveTrue` and wires `Matcher` cleanly at
startup - no errors.

**Decided:** No new human decision needed; the registry-pattern choice was
made to keep a plan promise, not to improvise around a blocker, so
implemented directly and flagged it.

**Changed/rejected:** None.

---

## 2026-11-30 — Task: T-08 — `NotificationSender` interface + Slack implementation

**Asked:** Implement T-08: `NotificationSender` interface + `SlackNotificationSender`
posting to a configured incoming webhook. Acceptance criteria explicitly
call for a test against "a plain embedded HTTP server" — not just "mockable,"
which T-05's `MockRestServiceServer` approach would have been a loose fit
for here, so used the JDK's own `com.sun.net.httpserver.HttpServer`
directly instead, matching ADR-5's literal wording.

**Proposed:** `NotificationPayload`/`DeliveryResult` records matching the
plan's shape exactly; `NotificationSender` interface; `SlackNotificationSender`
(Spring `RestClient`, no base URL since webhook URLs are absolute) builds a
`{"text": ...}` body and catches `RestClientException` broadly (covers both
non-2xx responses and connection-level failures) to always return a
`DeliveryResult`, never throw. Three tests against the embedded server:
successful post + payload shape, 500 response → failure result, and a
missing `webhookUrl` → failure result without attempting a network call.

**Problem hit:** First compile failed: a static factory method
`DeliveryResult.success()` collided with the record's own auto-generated
`success()` accessor (same name, different return type) — the Java
compiler rejected the record outright, not a runtime bug. Renamed the
factory to `ok()`.

**Verified:** All 11 tests pass (3 new). Also did the usual boot check
against real Postgres to confirm the new `@Component` wires cleanly into
the full context — clean start, no errors.

**Decided:** No new human decision needed.

**Changed/rejected:** None beyond the compile-error fix above.

---

## 2026-11-30 — Task: T-09 — Dispatcher

**Asked:** Implement T-09: `Dispatcher` resolves a pending `Notification`'s
user's channel config(s), calls the matching `NotificationSender`, records
a `DeliveryAttempt`, and updates `Notification.status`. The plan's testing
strategy (§9) calls this out as a Testcontainers-backed integration test.

**Problem hit:** `Dispatcher`, like `Matcher`, isn't wired to any scheduler
— that's T-10's job. Without that wiring there's no way to exercise it
against real Postgres on its own, so (now that auto mode was off) stopped
and asked rather than deciding alone.

**Decided:** Two questions, both answered with the recommended option:
(1) mocked unit test + real-Postgres boot check now, deferring the actual
persisted round-trip proof to T-10 (which exercises `Dispatcher` for real
anyway, very soon) rather than pulling T-10's wiring forward prematurely;
(2) `Dispatcher` loops over **all** of a user's active channel configs,
not just one — the natural implementation, and incidentally already T-12's
eventual multi-channel behavior for free (no observable change today,
since Option A still seeds exactly one config per user).

**Proposed:** `Dispatcher` + `ChannelConfigRepository.findByUserAndActiveTrue`.
`DispatcherTest` (mocked repositories, a tiny inline `NotificationSender`
stub) covers both required scenarios plus two extras: zero active channel
configs (→ `FAILED`, nothing saved) and an unregistered channel type (→
skipped, other channels still dispatch) — same isolation guarantee already
tested for `EventPoller` in T-06.

**Verified:** All 15 tests pass (4 new). Real-Postgres boot check confirms
the new query method resolves and `Dispatcher` wires cleanly.

**Changed/rejected:** None.

---

## 2026-11-30 — Task: T-10 — Wire and manually verify the walking skeleton (M1 milestone check)

**Asked:** Implement T-10: wire `EventPoller` → `Matcher` → `Dispatcher`
into the real scheduled pipeline, then manually verify against the live
USGS feed and a real Slack webhook, logging the result here as the M1
milestone check.

**Proposed:** Injected `Matcher`/`Dispatcher` directly into `EventPoller`
rather than a separate wiring/config class — it's already the one place
that knows an event is genuinely new, not a duplicate, so it's the natural
integration point; a separate orchestrator would add indirection with
nothing to justify it at this scale. Added the same per-item failure
isolation already used for sources: a matching or dispatch failure for one
event/notification is logged, not propagated, and doesn't block the rest
of the batch.

**Problem hit:** Updating `EventPollerTest` to the new constructor (adding
`Matcher`/`Dispatcher` mocks) failed with a Mockito/ByteBuddy error:
"Mockito cannot mock this class" for the concrete classes `Matcher` and
`Dispatcher` — a real tooling incompatibility between Mockito's inline
mock maker and this environment's JDK 24 (interfaces like
`EventRepository` were never affected, since mocking those doesn't need
bytecode retransformation). Fixed by adding
`src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker`
(`mock-maker-subclass`) to switch Mockito to its classic subclass-based
mock maker — a test-config-only fix, no dependency change, no production
code impact. All 18 tests pass after the fix (5 in `EventPollerTest`, up
from 2).

**Problem hit (second):** T-10's acceptance criterion wants a real Slack
webhook producing a visible message, but there's no real Slack workspace
available here. Asked the human: supply a real webhook URL, or substitute
something else for this one check. Chose to substitute a local stand-in.

**M1 milestone check — what was actually run:** Fresh `docker compose up`
(Postgres + Mailpit); a throwaway local
`com.sun.net.httpserver.HttpServer` (same tool as T-08's test, per ADR-5)
standing in for Slack's endpoint; app booted with
`DEMO_SLACK_WEBHOOK_URL` pointed at that stub and
`ingestion.poll-interval-ms` overridden to 10s for faster feedback; ran
for ~30s against the live USGS feed. Result: the stub received dozens of
real, correctly-shaped Slack messages (one per matching real earthquake,
e.g. `{"text":"*New earthquake alert*\nmagnitude: 2.9\nplace: 98 km SE of
Perryville, Alaska\n..."}`). Database check confirmed 276 real events
ingested, 228 matched the seeded low-threshold rule, all 228
`notifications` rows are `sent`, and all 228 `delivery_attempts` rows are
`success` with no errors — a joined sample of 5 rows showed clean
`sent`/`success` pairs. This is also the first real-DB proof of T-07's and
T-09's previously-mocked-only logic, closing those deferred items out in
substance even though their task entries aren't being reopened for it.

**Decided:** Both the wiring-location choice and the Mockito mock-maker
fix were applied directly (tooling fixes, not scope/design questions for
the human). The Slack-substitute decision was asked and answered as above.

**Changed/rejected:** None beyond the two fixes described above.

**Open item carried forward:** A real Slack workspace message still
hasn't been shown — set `DEMO_SLACK_WEBHOOK_URL` to a real incoming
webhook URL and rerun to close this out for real. Everything upstream of
the actual Slack delivery (ingestion, dedup, matching, dispatch, DB
persistence) is now proven against live, real-world data.

---

## 2026-11-30 — Task: T-11 — `EmailNotificationSender` (Mailpit)

**Asked:** Implement T-11: second `NotificationSender` using Spring Mail
against Mailpit. Acceptance criteria offer two test alternatives:
"retrievable from Mailpit's HTTP API" or "a successful SMTP transaction
against the test Mailpit container" (Testcontainers-shaped).

**Proposed:** Unlike Postgres, Mailpit doesn't need Testcontainers'
Docker-control capabilities for testing — once running, it's just a plain
network service. Applied the same combination used throughout: a mocked
unit test (`JavaMailSender` is an interface, unaffected by T-10's Mockito/
JDK24 concrete-class issue) for the logic (missing address, `MailException`
→ failure result), plus a real manual check against the actual
docker-compose Mailpit — satisfying the criterion's own first alternative
literally, not as a workaround.

**Verified:** Added a second `channel_configs` row (`channel_type='email'`)
for the seeded demo user via `psql`, then let the already-proven real
pipeline (T-10) run — no new wiring needed, `Dispatcher` already loops
over all active configs (T-09). 3 real emails, generated from real USGS
earthquakes flowing through the real pipeline, were confirmed via
`GET http://localhost:8025/api/v1/messages`: correct From
(`alerts@sonrisa.local`), To (`demo@sonrisa.local`), Subject ("New
earthquake alert"), and body content matching the real event data. All 21
tests pass (3 new).

**Problem hit:** `EmailNotificationSenderTest`'s `sender` field was
originally a field initializer (`new EmailNotificationSender(mailSender,
...)`), which runs *before* Mockito's `@Mock` field injection — left
`mailSender` null, NPE on every test. Moved construction into
`@BeforeEach`.

**Decided:** No new human decision needed; applied established patterns
directly.

**Changed/rejected:** `Dispatcher` required zero changes, as the
criterion specifically checks for — confirmed by inspection and by the
real dispatch succeeding without touching `Dispatcher.java`.

---

## 2026-11-30 — Task: T-12 — Multi-channel dispatch per user

**Asked:** Implement T-12: a user with multiple active channel configs
gets delivery attempted on all of them, independently. Noted upfront that
`Dispatcher` already does this (decided during T-09, specifically so this
would need no extra work) — so this task was really "prove it precisely,"
not "build it."

**Proposed:** Added `DispatcherTest.twoActiveChannelsEachProduceAnIndependentDeliveryAttemptAndOneFailingDoesNotStopTheOther`
— two registered senders (Slack fails, email succeeds), asserts exactly 2
`delivery_attempts` saves with the right per-channel status/error, and
`Notification` ending `SENT` overall. The existing "skipped" multi-config
test wasn't a close enough match (one of its two configs had no sender at
all).

**Verified (and a real wrinkle found along the way):** Did a clean
real-DB run — wiped `events`/`notifications`/`delivery_attempts`, seeded
both channel configs *before* any dispatch (T-11's check had added email
mid-stream, which was good enough for T-11 but too timing-dependent for a
precise T-12 proof), then ran the live pipeline. First attempt showed an
odd result: only 1 of 3 notifications got both channels attempted, with
one notification's email attempt happening ~10s after its Slack attempt.
Added a temporary debug log line rather than guessing, which showed
`Dispatcher` *did* correctly find both configs every time — the real
cause was that email sending is measurably slower than Slack's webhook
POST, and my test window was too short, killing the process mid-send.
Reran with a much longer window (75s): 12 of 13 notifications got exactly
2 independent, correctly-outcomed attempts; the 13th was simply cut off by
the same timing issue, not a `Dispatcher` defect. Removed the debug line
before finalizing. All 22 tests pass (1 new; no production code changed).

**Decided:** No new human decision needed.

**Changed/rejected:** None in production code. Learned that email
delivery latency is real and worth remembering for any future task that
assumes near-instant dispatch (none currently do).

---

## 2026-11-30 — Task: T-13 — Rule-creation UI

**Asked:** Implement T-13: a Thymeleaf screen for the logged-in user to
manage their `AlertRule`s and `ChannelConfig`s, with server-side
validation.

**Proposed:** `RuleController` + `rules.html` — create/toggle/delete for
both rules and channel configs, inline CSS (no static-asset pipeline
needed for one page). Two things decided without asking, flagged in
`docs/03-tasks.md`: (1) the UI only exposes `minMagnitude`, not `region` —
`EarthquakeFilterEvaluator` never implemented region filtering, so showing
a field with no enforcement behind it would be misleading; (2) "current
user" is an explicit placeholder (the only seeded user) since T-14 (auth)
doesn't exist yet and T-13 doesn't depend on it — no ownership checks on
the toggle/delete routes, since that's specifically T-14's job.

**Verified:** `RuleControllerTest` (`@WebMvcTest` + `MockMvc`, real
routing/binding/redirect behavior, repositories mocked) covers both valid
and invalid submissions for rules and channel configs, plus toggle/delete.
All 31 tests pass (9 new). Then, per the project's UI-testing norm, didn't
stop at unit tests — exercised the real running app against real Postgres
with `curl`: created a rule and a channel config, confirmed invalid
submissions (non-numeric magnitude, malformed Slack URL, email without
`@`) redirect with a flash error and persist nothing, confirmed
toggle/delete work. Strongest proof: restarted the poller after creating a
new rule via the UI and confirmed it matched a real USGS event and
produced a real `Notification` row — the literal first acceptance
criterion, proven against live data, not simulated.

**Problem hit (tooling, not product):** An early `curl -L -X POST` test
seemed to show a 400 error. Traced it to curl re-sending the original POST
body across the redirect (forcing `-X POST` across `-L` does this) to a
URL with a `;jsessionid=...` matrix parameter — a test-script artifact,
not a bug. Confirmed by re-running the same check as a plain POST then a
separate GET, which worked exactly as designed.

**Decided:** No new human decision needed.

**Changed/rejected:** None.

---

## 2026-11-30 — Task: T-14 — Auth stand-in

**Asked:** Implement T-14: Spring Security minimal setup, seeded users
with a static credential, gating the rules screen to the logged-in user's
own data. Unauthenticated access rejected; an authenticated user can only
touch their own rules/channel configs.

**Dependency decision:** Added `spring-boot-starter-security`. Treated as
pre-approved rather than a fresh ask — `02-plan.md` §8 names "Spring
Security's basic setup" explicitly, and T-14's own task description
(reviewed and approved during Phase 3) says the same — this wasn't an
unplanned addition.

**Proposed:** `SecurityConfig` — HTTP Basic, `/health` public, everything
else authenticated, CSRF disabled (plain HTML forms, no token wired in —
an accepted simplification for this stand-in). One static shared password
across all seeded users (`SecurityConfig.STATIC_PASSWORD`, explicitly
documented as not a real secret) via a `UserDetailsService` backed by
`UserRepository`. `is_admin` maps to `ROLE_ADMIN`/`ROLE_USER` but nothing
reads that yet — reserved for M3 as specified. `RuleController` now
resolves the user from a real `Authentication` parameter instead of
T-13's "only user there is" placeholder, and the toggle/delete routes
check resource ownership before acting (mismatched id treated the same as
nonexistent, not as an error that would leak existence).

**Problem hit:** `RuleControllerTest` needed `@Import(SecurityConfig.class)`
— `@WebMvcTest` doesn't auto-load arbitrary `@Configuration` classes, so
without it the test would've exercised a generic Spring Boot Test security
default rather than the real setup. Also hit a real test bug: bare
`new User(...)` fixtures have a null id until JPA persists them, so the
ownership check's `getId().equals(...)` NPE'd when testing two different
users. Fixed with `ReflectionTestUtils.setField` to fake distinct ids in
the test, rather than weakening the production comparison — comparing by
id (not email) is deliberate, since it avoids forcing a lazy `User` proxy
load.

**Verified:** All 34 tests pass (2 new covering cross-user ownership
directly). Then against the real running app + real Postgres: `/health`
stays public; `/rules` returns 401 with no or wrong credentials, 200 with
correct ones; inserted a genuine second user via `psql` and confirmed they
see an empty rule list (not the seeded user's) and that
`POST /rules/1/toggle` as that second user leaves the first user's rule
untouched in the database. Also hit and resolved an unrelated environment
snag: a stale app process from an earlier task's session was still
holding port 8080 against a since-destroyed Postgres container — killed
it before restarting cleanly.

**Decided:** No new human decision needed beyond the dependency
pre-approval noted above.

**Changed/rejected:** None.

---

## 2026-11-30 — Task: T-15 — Independent per-channel failure handling

**Asked:** Implement T-15: confirm and harden that `Dispatcher` isolates
each channel's failure, and that there's no retry.

**Found a real gap, not just a confirmation:** `Dispatcher`'s
`sender.send(...)` call had no try/catch. Isolation only held because
both current senders are well-behaved by their own contract (documented
to never throw) — nothing in `Dispatcher` itself enforced that. A future
or buggy `NotificationSender` throwing would have aborted the entire
dispatch, including the final `notificationRepository.save()`, skipping
every later channel in the loop, not just the broken one. This wasn't
theoretical cleanup — it's exactly the kind of gap "confirm and harden"
in the task description was pointing at.

**Proposed:** Wrapped the `send()` call in try/catch, converting an
unexpected exception into a `DeliveryResult.failure(...)` — same as any
other failure path, logged, no retry (this is still the one and only
attempt for that channel). Two new tests:
`senderThrowingUnexpectedlyDoesNotPreventOtherChannelsOrEscapeDispatch`
(a sender that throws instead of returning a result — the actual new
behavior under test) and `eachChannelIsAttemptedExactlyOnceNoRetryOnFailure`
(explicit call-count assertions, not just absence of retry logic). Noted
in `docs/03-tasks.md` that the "Slack fails + email succeeds" scenario in
the acceptance criteria was already covered by T-12's test for the
*returns-failure* case — this task's actual contribution was the
*throws-instead* case.

**Verified:** All 36 tests pass (2 new). Reconfirmed a clean app boot
against real Postgres since `Dispatcher.java` changed.

**Decided:** No new human decision needed.

**Changed/rejected:** None.

---

## 2026-11-30 — Task: T-16 — Admin: events screen

**Asked:** Implement T-16: a read-only admin screen listing recent events
with notification counts, gated by `is_admin`.

**Problem hit:** No admin user existed. T-04's seeder only ever created
one regular user, which would have made all of M3 undemoable without
manual DB surgery. Extended `DemoDataSeeder` with a second, independently
idempotent block seeding `admin@sonrisa.local`.

**Proposed:** `AdminController` + `admin-events.html`; gating done
path-based in `SecurityConfig` (`/admin/** -> hasRole("ADMIN")`),
consistent with the existing `/health` rule rather than introducing
method-level `@PreAuthorize` for one route. Added
`EventRepository.findTop50ByOrderByIngestedAtDesc` and
`NotificationRepository.countByEvent` (N+1 per event, acceptable at
Option A's scale — 50 rows doesn't justify a dedicated aggregate query).
Small nav link between `/rules` and `/admin/events`, shown only to
admins.

**Verified:** `AdminControllerTest` covers all three states —
unauthenticated (401), non-admin (403), admin (200 with data). All 39
tests pass (3 new). Then against the real app + real Postgres: same three
states confirmed via `curl`, ran a real poll cycle (275 events), and
confirmed the rendered screen's rows/counts match a direct `psql` query
exactly.

**Decided:** No new human decision needed.

**Changed/rejected:** None.

---

## 2026-11-30 — Task: T-17 — Admin: delivery outcomes screen

**Asked:** Implement T-17: extend the admin area with a read-only
`delivery_attempts` view joined to notification/user/event, showing
status/timestamp/channel/error.

**Caught a real correctness risk before it shipped:** `open-in-view` was
deliberately set `false` in T-01, so the Hibernate session is gone by the
time Thymeleaf renders. This is the first admin screen to need
`DeliveryAttempt`'s lazy associations (`notification`, its `user`/
`event`, `channelConfig`) — touching any of them from the template
without eager loading would throw `LazyInitializationException`, not
just an extra query. Added `DeliveryAttemptRepository.findRecentWithDetails`,
a `JOIN FETCH` query loading everything the template needs in one pass.

**Why this specifically needed real verification:** this exact failure
mode is invisible to `@WebMvcTest`/mocked-repository tests — a mock
returns whatever object graph the test constructs directly, no real
session to close, so a missing `JOIN FETCH` would pass every unit test
and still blow up against real data. Against the real app + real
Postgres: added an email channel config via `psql` (T-11/T-12's approach)
to get real success rows alongside real Slack failures, and confirmed the
rendered screen shows both correctly with no `LazyInitializationException`
— `error_message` populated on failure, empty on success.

**Verified:** All 42 tests pass (3 new, `AdminControllerTest`).

**Decided:** No new human decision needed.

**Changed/rejected:** None.

---

## 2026-11-30 — Task: T-18 — Admin: users & rules screen (with redaction) — M3 complete

**Asked:** Implement T-18: read-only view of users, their rule summaries,
and channel types/active flags — never the raw `config` secret. A test
must confirm the rendered response never contains it.

**Proposed:** `AdminController.ChannelSummary` — a projection record
(`id`, `channelType`, `active`) with no `config` field at all, so the
model never even receives the raw `ChannelConfig` entity for this screen.
This makes the redaction structural rather than a matter of template
discipline: it's not just that `${cc.config}` isn't in the template today,
it's that there's no `config` to reference even if someone added it
later. `AlertRule.filters` is passed through directly, since filter
values aren't secrets — only `channel_configs.config` is.

**Verified:** `AdminControllerTest` includes the exact test the acceptance
criterion asks for: render with a real secret-looking webhook URL,
assert it's absent from the response (plus the `webhookUrl` key name
itself), while the user's email/rule category/channel type are present.
All 45 tests pass (3 new). Then against the real app + real Postgres:
non-admin still gets 403, and grepped the actual rendered HTML for the
real seeded placeholder secret and for `webhookUrl` — zero matches for
both, with the summary info rendering correctly.

**Decided:** No new human decision needed.

**Changed/rejected:** None.

This completes **M3 — Admin view** (T-16, T-17, T-18).

---

## 2026-11-30 — Phase 5: Review

**Asked:** Act as a strict senior reviewer of the codebase against the
brief and `docs/02-plan.md`. Write `docs/04-review.md` with brief
compliance (yes/partial/no + evidence), an extensibility check (actually
sketch adding a dummy third channel, count files changed, fix if it
exceeds the plan's promise), and bugs/security/missing-tests/rough edges
ranked by severity. Then fix the high-severity items as new T-9X tasks
using the same task loop.

**Proposed:** Read through the real code (not from memory) before
writing anything: `RuleController`, `DemoDataSeeder`, `rules.html`,
grepped for `th:utext` (XSS check — none found), inventoried test files
against source files to find coverage gaps, and pulled the plan's exact
channel-extensibility wording to check the trace against the literal
promise rather than my recollection of it.

**Brief compliance:** alerts/email+Slack/extensibility/admin all met;
"breaking news, market movements, natural disasters" only partially —
one disaster sub-type (earthquakes) implemented, news/markets never
built. Not an oversight — `01-scope.md` named this trade-off explicitly
up front as Option A's scope.

**Extensibility check:** traced adding a `TeamsNotificationSender`
without writing it — 1 new file (`TeamsNotificationSender.java`), 2
edited (`RuleController.java`'s hardcoded channel-type validation,
`rules.html`'s `<select>`). Zero change to `Matcher`, `Dispatcher`, or
the schema. This matches `02-plan.md` §4's literal promise — it even
lists the UI touch as step 4 of "the whole job" — so the review's own
trigger condition ("if more than the plan promised") wasn't met. No fix
applied for this one; noted the two-channel-type hardcoding as a
low-severity rough edge instead, left alone.

**Findings, ranked:** one **high** — `DemoDataSeeder.seedDemoUser()`
makes three separate, independently-committing saves (user, rule,
channel), and the idempotency check only looks at the user's existence;
a crash between saves (a scenario this review hit for real, repeatedly,
by design, across earlier tasks' timed manual-verification runs) leaves
a permanently half-seeded demo with no self-healing path, and zero test
coverage exists for the class at all. Four **medium** findings logged but
not fixed (a silent `0.0` coercion in `EarthquakeFilterEvaluator` with no
live trigger today; the missing seeder test, bundled into the same fix as
the atomicity bug; synchronous single-threaded dispatch latency — real,
per T-12's own measurements, but squarely inside what `01-scope.md`
already excluded as "horizontal scaling, queues, distributed workers";
and `EventPoller`'s in-memory lookback resetting on restart). Several
**low/accepted** items restated for completeness (CSRF off, shared static
password, HTTP Basic over plain HTTP, no README yet — tracked as T-23)
plus the standing, non-code-fixable gap that Testcontainers has never
worked in this environment, so every "integration test" in the project
has been either mocked or manually verified against real services.

**Decided:** Only the one high-severity finding (H1) gets fixed now,
as T-91, added to `docs/03-tasks.md` under a new "M9x — Review fixes"
heading (kept separate from M1–M4's numbering so it's visible that this
was found by review, not pre-planned).

**Changed/rejected:** None — this was a documentation/analysis step; the
actual fix is T-91, implemented next.

---

## 2026-11-30 — Task: T-91 — Fix `DemoDataSeeder` atomicity + add test coverage

**Asked:** Implement T-91 (from the Phase 5 review's H1 finding): fix the
non-atomic seeding and add the test coverage that never existed for this
class, with a criterion specifically demanding this be "verified by a
test, not just reasoning about `@Transactional`."

**Problem hit (and why it reshaped the fix):** That exact phrasing in the
criterion was itself the discovery — `@Transactional`'s rollback only
works through a Spring-managed proxy, and a plain unit test instantiating
`new DemoDataSeeder(...)` directly never goes through one, so no mocked
test could actually exercise `@Transactional` rollback here. Same shape
of wall as every Testcontainers-blocked task this session. Redesigned the
fix instead of forcing the originally-assumed approach to fit: each piece
(user, rule, channel) is now checked and created independently, so the
method is idempotent per-piece and self-heals on the next run no matter
where a prior run died — a fix that's also directly testable with plain
mocks, which `@Transactional` never would have been in this environment.

**Verified:** `DemoDataSeederTest` (4 new tests) covers fresh-seed,
fully-seeded no-op, and the two partial-state scenarios H1 described.
Then — not satisfied with mocked coverage alone for a bug about real
process death — reproduced the exact broken state for real: seeded
normally against real Postgres, deleted only the `alert_rules`/
`channel_configs` rows via `psql` (user row left standing, exactly H1's
scenario), rebooted, and confirmed the log shows the rule/channel being
repaired with no "seeded demo user" line (not recreated) and the row
counts landing at exactly 2/1/1 (no duplication). A third boot confirmed
the now-healed state is a clean no-op. All 49 tests pass (4 new).

**Decided:** No new human decision needed — the redesign was a direct
consequence of the acceptance criterion's own testability demand, not a
judgment call requiring sign-off.

**Changed/rejected:** The originally-implied `@Transactional` approach
was dropped in favor of the self-healing redesign, for the reason above.

---

## 2026-11-30 — Final phase: README.md and docs/AI-USAGE.md

**Asked:** Write `README.md` (what it is, architecture summary linking
the docs, how to run it locally, how to configure email/Slack
credentials, how to run the tests, a demo walkthrough, and "how to add a
new channel" in under 10 steps) and `docs/AI-USAGE.md` (written for the
reviewer: the scope→plan→tasks→implement→review workflow and why, where
AI saved the most time, where the human overrode/corrected it with
concrete `ai-log.md` examples, what was verified manually and how, and
limitations/what would be done differently — honest, not oversold). Link
everything from the README.

**Proposed:** `docs/AI-USAGE.md` cites six concrete override/correction
examples directly from this log (the Option A scope choice over the
AI's Option B recommendation; the full Node/TS→Java/Spring stack
replacement; the one-real-one-stub→both-real channel decision; T-09's
two directly-asked design questions; T-10's local-stub-over-real-Slack
substitution; T-91's acceptance criterion forcing the `@Transactional`
approach to be dropped) rather than reconstructing examples from memory.
It also states plainly that nearly all "manual verification" in this
project was AI-executed and human-reviewed, not independently reproduced
by the human outside the session — a materially weaker form of evidence
than it might otherwise sound like, and the Limitations section says so.
`README.md`'s "how to add a new channel" section is the literal trace
from `docs/04-review.md`'s extensibility check (6 steps, 1 new file + 2
edited), not a re-derived or idealized version of it.

**Problem hit:** Neither document's content could honestly claim M4 is
finished — T-19 (reliability edge cases), T-21 (a dedicated Compose
finalization pass), T-22 (a dedicated security pass), and T-24 (a final
ai-log close-out) were never done as discrete tasks, and T-20 (Slack
contract tests) is largely already covered by T-08's existing test but
was never formally ticked as its own line item. Named all of this
explicitly in both documents rather than letting the README's tone imply
a fully completed plan.

**Decided:** Marked T-23 (README) done, out of its originally-planned
sequence (it listed T-21 as a dependency, which was never done as its
own task) — directly requested as part of this "final phase," alongside
a new, not-originally-planned task for `docs/AI-USAGE.md` (T-23b).

**Changed/rejected:** None in code — this was a documentation step. The
`docs/03-tasks.md` dependency chain (`T-23` → `T-21`) was knowingly not
honored in sequence; noted as a deviation there rather than silently
ignored.

**Verified:** Re-ran `mvn test` before writing the README's test-count
claim (49 passing) rather than citing a remembered number, and grepped
the test sources for actual Testcontainers usage (found only a comment
referencing it, no real invocation) before claiming `mvn test` runs
without Docker.

---

## 2026-11-30 — Task: T-19 — Reliability edge-case coverage

**Asked:** Implement T-19: tests for three scenarios beyond the happy
path — concurrent/duplicate ingestion under load, a failed delivery
staying `failed` with no retry, an inactive rule never notifying.

**Checked existing coverage first, before writing anything.** Two of
the three scenarios were already directly and explicitly covered:
`DispatcherTest.eachChannelIsAttemptedExactlyOnceNoRetryOnFailure` (T-15)
and `MatcherTest.inactiveRuleIsSkippedEvenIfReturnedByTheRepository`
(T-07). No redundant tests added for either — cited instead of padded.

**Proposed:** For "under load," the existing dedup tests only covered
1-2 events. Added a 30-event batch test with a third duplicates,
proving dedup counting holds at volume. For genuine *concurrency* — not
testable with a mock, since mocks have no real transaction semantics —
ran two actual simultaneous Postgres transactions racing to insert the
identical key (one held open with `pg_sleep(3)`, the other arriving
mid-window): the second blocked, then failed with a real
`unique_violation` once the first committed, leaving exactly one row.
Stronger evidence than T-06's sequential-restart proof, since it's an
actual race, not two polls at different times.

**Closed a real-world gap along the way:** the inactive-rule scenario
had only ever been unit-tested, never shown against live data. Toggled
the seeded rule inactive via `psql`, ran a real poll cycle against the
live USGS feed (298 real events ingested, 0 notifications — confirmed
not a fluke by then re-enabling the rule and watching 19 of 21 events
match immediately on the next cycle).

**Problem hit (minor, resolved):** The first attempt at the inactive-rule
real-world check showed 0 events *and* 0 notifications — initially
indistinguishable from "working as intended" vs. "nothing was even
ingested." Checked the USGS API directly with `curl` (responsive,
298 real results) to rule out an API-side issue, then retried with a
longer window and got a genuine 298/0 result — the first attempt had
simply been killed before the first poll cycle completed, not a bug.

**Verified:** All 50 tests pass (1 new). Real evidence for all three
scenarios, not just the two that were already unit-tested.

**Decided:** No new human decision needed.

**Changed/rejected:** None.

---

## 2026-11-30 — Task: T-22 — Security pass

**Asked:** Implement T-22: confirm secrets never appear in logs or admin
responses; `.gitignore` covers local secret/config files; re-confirm no
undisclosed dependency.

**This "confirm" pass found a real leak, not just confirmed one didn't
exist.** Didn't assume `channel_configs.config` (already redacted on the
T-18 users screen) was the only path to a leak — checked empirically
what Spring actually puts in exception messages, rather than trusting
intuition. Wrote a throwaway test hitting an unreachable host directly
through `RestClient`: `ResourceAccessException.getMessage()` embeds the
full request URL. For a Slack incoming webhook, **the URL is the
secret**. `SlackNotificationSender` was passing that raw message into
`DeliveryResult.failure(...)`, which lands in `delivery_attempts.error_message`
and renders on the T-17 admin-deliveries screen — a real leak into the
admin UI on a connection-level failure, invisible to every prior manual
check because those only ever exercised the HTTP-level "no_team" 404
case (which was already safe — `HttpStatusCodeException`'s message never
contains the URL).

**Proposed:** Split the catch in `SlackNotificationSender`:
`HttpStatusCodeException` (safe, passed through) vs. the broader
`RestClientException` (message withheld, exception class name only).
Applied the same treatment to `EmailNotificationSender` for consistency
with `02-plan.md` §8's explicit "webhook URL / email address" grouping —
even though the specific `MailException` subtypes checked
(`MailSendException`, `MailParseException`) didn't embed the address in
the cases tried; chose not to trust that holds for every subtype.
Also hardened `Dispatcher`'s own T-15 catch-all for an unexpected sender
exception, since it has no way to know whether some future sender's
message is safe either — now withholds the message, keeps the stack
trace for the log.

**Problem hit:** The existing
`DispatcherTest.senderThrowingUnexpectedlyDoesNotPreventOtherChannelsOrEscapeDispatch`
asserted the raw exception message appeared in the stored error —
exactly the behavior just intentionally reversed. Updated it to assert
the opposite (class name present, the message's secret-looking text
absent), and gave the thrown exception a deliberately secret-looking
message so the test actually proves something.

**Verified:** Three new/updated unit tests force each path (a genuine
unreachable-host connection failure for Slack; a mocked
`MailSendException` with a deliberately secret-looking message for
Email; the updated Dispatcher case). Then real, end-to-end proof: booted
the app with `DEMO_SLACK_WEBHOOK_URL` pointed at an unreachable host
containing an obvious fake token, let a real poll cycle hit it, and
grepped the real `delivery_attempts.error_message` column, the actual
rendered `/admin/deliveries` HTML, and the application's own log output
— zero occurrences of the token anywhere, sanitized
`ResourceAccessException` message still visible. All 52 tests pass.

Also: added defensive `.gitignore` patterns for local secret files
(none exist today, but the criterion asks for coverage regardless), and
re-read all 12 `pom.xml` entries against this log — all accounted for
(10 from T-01's stack, `spring-boot-starter-security` from T-14,
pre-approved both times).

**Decided:** No new human decision needed.

**Changed/rejected:** `SlackNotificationSender`'s and
`EmailNotificationSender`'s error-message handling, and `Dispatcher`'s
catch-all, all changed from "pass the exception message through" to
"sanitize it" — a real behavior change driven by what this pass found,
not a preventive guess.
