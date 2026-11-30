# 02 — Plan

Scope: **Option A (Minimal)** per `docs/01-scope.md`, with the channel-scope
amendment logged there: one live event source (USGS earthquakes), **both**
Email and Slack built end-to-end for real, a two-screen UI (user-facing rule
creation + a read-only admin screen). Tech stack below was supplied directly
by the human and reviewed by the AI; no blocking concerns were found.

## 1. Tech stack

| Area | Technology | Why |
|---|---|---|
| Backend | **Java 21, Spring Boot, Maven** | Spring MVC handles both the event-ingestion/polling side and the UI; Maven gives a reviewer a familiar, standard way to build and run tests (`mvn test`, `mvn spring-boot:run`). |
| Persistence | **PostgreSQL, Spring Data JPA, Flyway** | Stores alert rules, events, and delivery attempts. A DB-level uniqueness constraint on the incoming event's external ID prevents duplicate processing. Flyway makes the schema reproducible and versioned. |
| UI | **Thymeleaf + a little CSS** | Two screens are enough for the demo: one for users to create alert rules, one read-only admin screen for events and delivery outcomes. Both run in the same application — no separate frontend build. |
| Email | **Spring Mail + Mailpit** | Sends via SMTP; Mailpit gives a local inbox to inspect delivered messages during the demo, with no real provider signup needed. |
| Slack | **Incoming webhook via Spring `RestClient`** | A configured webhook delivers messages; request payload and failure handling are verified against a local HTTP stub in tests. A one-off test against a real Slack workspace gives separate, independent evidence of live delivery. |
| Channel extensibility | **A Java `NotificationSender` interface** | Email and Slack get their own implementations behind one contract. Adding a channel — even one needing its own config or UI fields — leaves alert-matching logic untouched. |
| Testing / local setup | **JUnit 5, Spring Boot Test, Testcontainers, Docker Compose** | Rule matching is tested in isolation; Testcontainers-backed PostgreSQL integration tests cover duplicate ingestion and delivery status; Compose brings up PostgreSQL + Mailpit for local running and the demo. |

This was accepted as proposed — reviewed against the plan already in place
(architecture, data model, channel/source abstractions below are unchanged in
shape; only their concrete realization moved from the AI's original
Node.js/TypeScript proposal to this stack). See ADR-2/ADR-3 in §10.

## 2. Architecture overview

```mermaid
flowchart LR
    subgraph Ingestion
        SRC[EventSource: USGS Earthquakes] -->|raw payload| NORM[Normalizer]
    end
    NORM -->|canonical Event, deduped by source+external_id| EVT[(events)]
    EVT --> MATCH[Matcher]
    RULES[(alert_rules)] --> MATCH
    MATCH -->|match: user + rule + event| DISPATCH[Dispatcher]
    DISPATCH --> CHAN[NotificationSender: Slack / Email]
    CFG[(channel_configs)] --> CHAN
    CHAN --> ATT[(delivery_attempts)]
    ATT --> ADMIN[Admin View]
    USERS[(users)] --> ADMIN
    RULES --> ADMIN
    EVT --> ADMIN
```

Concretely: a Spring `@Scheduled` poller calls each registered `EventSource`
on an interval → `Normalizer` turns the source-specific payload into a
canonical `Event` JPA entity, persisted with a dedup constraint on
`(source, external_id)` → `Matcher` runs active `AlertRule`s (loaded via
Spring Data JPA repositories) against new events → each match becomes a
`Notification` → `Dispatcher` resolves the user's `ChannelConfig` and
delegates to the matching `NotificationSender` bean → every attempt is
persisted to `delivery_attempts` → Thymeleaf controllers render the
rule-creation and admin screens straight off the same JPA repositories.

## 3. Data model

```mermaid
erDiagram
    USERS ||--o{ ALERT_RULES : "defines"
    USERS ||--o{ CHANNEL_CONFIGS : "configures"
    ALERT_RULES ||--o{ NOTIFICATIONS : "triggers"
    EVENTS ||--o{ NOTIFICATIONS : "matched by"
    NOTIFICATIONS ||--o{ DELIVERY_ATTEMPTS : "attempted via"
    CHANNEL_CONFIGS ||--o{ DELIVERY_ATTEMPTS : "used by"
```

| Entity | Key fields | Notes |
|---|---|---|
| **users** | `id`, `name`, `email`, `is_admin`, `created_at` | `is_admin` is the whole auth-stand-in gate on the admin screen. |
| **alert_rules** | `id`, `user_id` (FK), `category` (`'earthquake'` for now), `filters` (JSON: e.g. `{min_magnitude, region}`), `is_active`, `created_at` | `filters` stored as a JSON(B) column so new categories don't need schema migrations. |
| **channel_configs** | `id`, `user_id` (FK), `channel_type` (`'email'` \| `'slack'`), `config` (JSON: address or webhook URL), `is_active` | One row per channel a user has configured; secrets in `config` are never returned by any read path (see §8). |
| **events** | `id`, `source`, `external_id`, `category`, `payload` (normalized JSON), `occurred_at`, `ingested_at` | Unique constraint on `(source, external_id)`, applied via a Flyway migration — this *is* the dedup mechanism. |
| **notifications** | `id`, `alert_rule_id` (FK), `event_id` (FK), `user_id` (FK), `status` (`pending`\|`sent`\|`failed`), `created_at` | One row per (rule, event) match — the thing that gets dispatched. |
| **delivery_attempts** | `id`, `notification_id` (FK), `channel_config_id` (FK), `attempted_at`, `status` (`success`\|`failure`), `error_message` | Append-only; today exactly one attempt per notification (no retry loop — see §6), but the shape already supports more. |

Implemented as JPA entities, schema versioned via Flyway migrations under
`src/main/resources/db/migration`.

## 4. Channel abstraction

```java
public interface NotificationSender {
    String type(); // "email" | "slack" | ...
    DeliveryResult send(NotificationPayload payload, ChannelConfig config);
}

public record NotificationPayload(
    String title, String body, Event event, AlertRule alertRule, User user
) {}

public record DeliveryResult(boolean success, String error) {}
```

**Registration:** each implementation (`EmailNotificationSender`,
`SlackNotificationSender`) is a Spring-managed bean; the `Dispatcher` is
injected with `List<NotificationSender>`, indexed by `type()` into a lookup
map at startup. The `Dispatcher` never references a concrete sender class —
it resolves one by the `channel_type` on the user's `ChannelConfig`.

**Both channels are built for real** under this plan (amending the original
Option A assumption of one real + one stub): `EmailNotificationSender` sends
via Spring Mail to Mailpit; `SlackNotificationSender` posts to a configured
incoming webhook via `RestClient`. See ADR-4 in §10.

**Adding a new channel (e.g. Teams or SMS) — the whole job:**
1. Implement `NotificationSender` (e.g. `TeamsNotificationSender` — POST to
   a Teams incoming webhook, same shape as Slack's).
2. Add `"teams"` to the `channel_type` values and whatever `config` shape it
   needs (e.g. `{ "webhookUrl": ... }` — no schema migration, `config` is
   already JSON).
3. Register it as a `@Component` — Spring picks it up into the injected
   `List<NotificationSender>` automatically.
4. Add a config field in the (future) channel-setup UI.

No change to `Matcher`, `Dispatcher`, or the DB schema. This is the concrete
artifact that answers the brief's "make it flexible enough that we can add
more channels later."

## 5. Pluggable event sources

Same pattern, mirrored:

```java
public interface EventSource {
    String category(); // "earthquake" | "markets" | "news"
    List<RawEvent> poll(Instant since);
    Event normalize(RawEvent raw);
}
```

Each source is a Spring-managed bean; a scheduler component (`@Scheduled`)
calls `poll()` on each registered `EventSource` at its configured interval,
runs results through `normalize()`, and persists via the JPA repository,
relying on the DB unique constraint to no-op already-seen events.

**Adding a new source (e.g. markets via Alpha Vantage):** implement
`EventSource`, register it as a `@Component`, add its interval/API key to
config. No change to `Matcher` or anything downstream — a new `category`
value just needs `alert_rules` to support it, which the JSON `filters`
column already allows.

(Still one source wired for this plan: USGS earthquakes — unchanged from
`01-scope.md`.)

## 6. Reliability

- **Deduplication:** enforced at the DB layer — a unique constraint on
  `(source, external_id)` in `events`, applied via Flyway migration. A
  re-poll that returns an already-seen event is a no-op insert.
- **Retries:** **none, by design, in Option A.** A failed `delivery_attempt`
  is recorded with its error and the `notification` stays `failed` —
  nothing auto-retries. This is an explicit scope cut (full retry/backoff is
  an Option B/C feature per `01-scope.md`), but the data model doesn't block
  adding it later: a retry would just be another row in `delivery_attempts`
  against the same `notification`.
- **Rate limiting:** not needed at this scale (one source, low event
  volume); not built.
- **Failure handling:** each notification's send is wrapped
  independently — one user's bad Slack webhook URL or a Mailpit hiccup can't
  block delivery to anyone else. Failures are visible, not silent: logged to
  `delivery_attempts` and surfaced on the admin screen (§7).
- **If Slack/email is down:** the send fails, is recorded as `failure` with
  the provider's error message, and the notification is left in that state.
  Nothing crashes, nothing blocks the next poll cycle or the next user's
  notification. Recovering a `failed` notification is a manual concern for
  now (no "retry" admin action in Option A).

## 7. Admin view

Two Thymeleaf screens:

- **Rule creation (user-facing, not admin)** — a user creates/manages their
  own alert rules (category, filters) and channel configs. Gated by basic
  auth (see §8), scoped to the logged-in user.
- **Admin (read-only, gated by `users.is_admin`)** — events ingested and
  delivery outcomes (status, timestamp, error if any), joined back to the
  notification/user/event. This goes slightly beyond `01-scope.md`'s literal
  "list users, list alerts" line, but it's the most convincing evidence the
  system actually works, and the data model already captures it for free.

No create/edit/delete actions from the admin screen — alert rules and
channel configs are managed by their owning user on the other screen, not by
admins.

## 8. Security basics

- **Secrets:** SMTP host/Mailpit config and any system-level settings live
  in `application.yml` with environment-variable overrides, split by Spring
  profile (`local`/`test`/`demo`). Per-user secrets (e.g. each user's own
  Slack webhook URL) live in the `channel_configs.config` JSON column.
  Nothing is committed to the repo.
- **Auth:** per the Phase 1 assumption — a minimal stand-in, not a real
  identity system: a small seeded set of users, a static bearer
  token/basic-auth credential checked on mutating endpoints; `is_admin`
  gates the admin screen. No password flow, no sessions beyond what Spring
  Security's basic setup provides.
- **Webhook/API key handling:** USGS needs no key. Any future source/channel
  needing one comes from config/env vars, never hardcoded, never logged. Any
  read path that returns `channel_configs` (e.g. to the admin screen)
  redacts the `config` JSON — shows `channel_type`/`is_active` only, never
  the webhook URL or address.
- **Input validation:** `alert_rules.filters` is validated against a
  per-category schema before being stored, so a malformed rule can't produce
  confusing `Matcher` behavior later.

## 9. Testing strategy

| Level | What | How |
|---|---|---|
| **Unit** | `Matcher` (event + rule filters → match/no-match), `Normalizer` (raw USGS payload → canonical `Event`), notification payload formatting | Plain JUnit 5, no Spring context, no I/O. |
| **Integration** | Dedup on repeated ingestion, delivery status after send | Spring Boot Test + **Testcontainers** running real PostgreSQL — exercises the actual unique constraint and JPA repositories, not a fake. |
| **Slack webhook contract** | Request payload shape and failure handling for `SlackNotificationSender` | A **plain embedded HTTP test server** (e.g. Java's built-in `HttpServer`) stands in for the webhook endpoint — no WireMock dependency added (see ADR-5). |
| **Local/demo** | Full stack running end-to-end against real Postgres + Mailpit + a real Slack webhook | `docker compose up` (Postgres + Mailpit) plus `mvn spring-boot:run`; Slack verified once against a real workspace for independent evidence, documented as a manual step, not part of the automated suite. |

## 10. Key decisions (ADR-style)

**ADR-1 — Scope: Option A (Minimal), channel scope later widened**
- *Decision:* One event source, read-only admin, both channels built for real (amended from the original one-real-one-stub assumption).
- *Alternatives:* Option B (two sources, two channels, fuller admin); Option C (production v1); the original one-real-one-stub channel split.
- *Why:* Human choice, logged in `docs/ai-log.md` and `docs/01-scope.md`'s amendment — kept one event source for a short timeline, but the chosen stack (Mailpit + webhook) makes both channels cheap enough to build for real rather than stub one.

**ADR-2 — Java 21 + Spring Boot over the AI's original Node.js/TypeScript proposal**
- *Decision:* Java/Spring for the whole app.
- *Alternatives:* Node.js + TypeScript + Express (AI's original proposal).
- *Why:* Human-supplied stack; reviewed and accepted — Maven gives a reviewer a familiar build/test path, and Spring's ecosystem (Data JPA, Mail, Scheduled, Security basics) covers every piece this app needs without extra glue.

**ADR-3 — PostgreSQL + Spring Data JPA + Flyway over SQLite**
- *Decision:* Real PostgreSQL, managed via JPA entities and Flyway migrations.
- *Alternatives:* SQLite + hand-written SQL (AI's original proposal, chosen there specifically to avoid standing up a DB server).
- *Why:* Docker Compose + Testcontainers remove the original objection (DB-server friction) and this stack already needs Compose for Mailpit, so running Postgres alongside it is free. Flyway gives a reproducible, versioned schema.

**ADR-4 — Both channels built for real, not one real + one stub**
- *Decision:* `EmailNotificationSender` (Spring Mail → Mailpit) and `SlackNotificationSender` (webhook via `RestClient`) are both fully implemented.
- *Alternatives:* Build one for real (e.g. Slack) and leave the other as an interface-conforming stub, per the original Option A plan.
- *Why:* Human decision — the chosen stack makes both channels nearly equal effort, and the brief explicitly names both email and Slack, so building both for real is a stronger demonstration of the extensibility requirement than the original minimal cut.

**ADR-5 — Plain embedded test server over WireMock for the Slack stub**
- *Decision:* Use a lightweight embedded HTTP server (e.g. Java's built-in `HttpServer`) to verify `SlackNotificationSender`'s request payload and failure handling in tests.
- *Alternatives:* WireMock (richer stubbing/verification DSL, but a new test-scope dependency).
- *Why:* Human decision — avoids adding a dependency for what a few lines of embedded-server code can verify directly.

**ADR-6 — Registry/interface pattern over a plugin framework for channels & sources**
- *Decision:* Plain interfaces (`NotificationSender`, `EventSource`) with Spring-managed beans auto-collected by type/category.
- *Alternatives:* A dedicated plugin-loading framework.
- *Why:* Spring's own dependency injection already gives registry behavior for free (`List<NotificationSender>` injection) — a separate plugin framework would solve a problem Spring already solves.

**ADR-7 — No retry/backoff queue in this phase**
- *Decision:* Failed deliveries are recorded, not retried.
- *Alternatives:* In-process retry with backoff; a durable job queue.
- *Why:* Explicitly out of Option A's scope per `01-scope.md`; `delivery_attempts` is already shaped to support attempts-plural if this is added later.

---

**Resolved:** both open items from the previous draft of this plan (tech
stack; which channel(s) to build for real) are now settled — see ADR-2
through ADR-5 above. Next step is Phase 3 (Tasks): `docs/03-tasks.md`.
