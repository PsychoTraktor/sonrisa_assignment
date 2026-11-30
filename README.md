# Alerts

A take-home assignment: users set up alerts for real-world events
(currently earthquakes, via USGS) and get notified over email and Slack
when one matches. Built with an eye toward "we can add more channels
later" being literally true, not just claimed — see
["How to add a new channel"](#how-to-add-a-new-channel) below, which is
the same trace written up in [`docs/04-review.md`](docs/04-review.md).

This is an Option A (minimal) submission by deliberate choice, not an
oversight — see [`docs/01-scope.md`](docs/01-scope.md). How AI was used
to build it is written up honestly in
[`docs/AI-USAGE.md`](docs/AI-USAGE.md).

## Architecture, in short

```
EventSource (USGS) --poll--> Normalizer --> events (dedup by source+external_id)
                                                  |
                                                  v
                                              Matcher  <-- alert_rules
                                                  |
                                                  v
                                            Dispatcher  <-- channel_configs
                                            /          \
                                  NotificationSender  NotificationSender
                                      (Slack)              (Email)
                                                  |
                                          delivery_attempts
```

Ingestion, matching, and dispatch are wired together in one scheduled
pass (`EventPoller`, which calls `Matcher` then `Dispatcher` for every
genuinely new event). Full detail — tech stack, data model, the channel/
source extensibility design, reliability and security decisions, ADRs —
is in [`docs/02-plan.md`](docs/02-plan.md). The task-by-task build log,
including every deviation from the plan and why, is
[`docs/03-tasks.md`](docs/03-tasks.md) and [`docs/ai-log.md`](docs/ai-log.md).
A post-build review against the brief and the plan is
[`docs/04-review.md`](docs/04-review.md).

## Running it locally

Requires Docker and JDK 21+ (tested with Java 21 targeted, built/run
here under Corretto 24 — the compiler targets release 21 regardless of
which JDK you build with).

```bash
docker compose up -d        # Postgres on 5432, Mailpit on 1025 (SMTP) / 8025 (web UI)
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

On first boot it seeds two users (see [Demo walkthrough](#demo-walkthrough)
below) and runs Flyway migrations automatically. Visit
<http://localhost:8080/rules>.

To stop and wipe everything: `docker compose down -v`.

## Configuring email/Slack credentials

**Email** needs no configuration for the demo: `local`/`demo` profiles
point Spring Mail at Mailpit's SMTP port (1025), a fake local inbox, not
a real provider. Open <http://localhost:8025> to see sent messages.

**Slack** is seeded with a placeholder webhook URL (it will fail to
send — this is expected and visible in `/admin/deliveries`). To see a
real Slack message:

- Set `DEMO_SLACK_WEBHOOK_URL` to a real [Slack incoming webhook](https://api.slack.com/messaging/webhooks)
  URL **before** the first boot (it's only read during initial seeding):
  ```bash
  DEMO_SLACK_WEBHOOK_URL=https://hooks.slack.com/services/... mvn spring-boot:run -Dspring-boot.run.profiles=local
  ```
- Or add your own channel after boot via the `/rules` UI (log in, use the
  "Add channel" form — no restart needed).

Either way, no real secret is ever hardcoded or committed — see
`docs/02-plan.md` §8 and the `SecurityConfig`/`DemoDataSeeder` source.

## Running the tests

```bash
mvn test
```

This runs **without Docker** — every current test is either a plain
unit test or a Spring MVC slice test (`@WebMvcTest`) with mocked
repositories; none of them spin up Testcontainers, despite the
dependency being in `pom.xml` for future use. (Why it's unused today —
a real, still-open environment limitation — is covered honestly in
`docs/AI-USAGE.md`'s Limitations section.) 49 tests, all passing as of
this writing.

## Demo walkthrough

1. `docker compose up -d` then `mvn spring-boot:run -Dspring-boot.run.profiles=local`.
2. Open <http://localhost:8080/rules>. Log in with HTTP Basic auth:
   - Regular user: `demo@sonrisa.local` / `demo-password`
   - Admin: `admin@sonrisa.local` / `demo-password`

   (One static password shared by every seeded user — a deliberate,
   documented auth stand-in, not an oversight; see `docs/02-plan.md` §8.)
3. As the demo user, you'll see one pre-seeded earthquake rule
   (`minMagnitude: 1.0`, intentionally low so it matches real events
   quickly) and one Slack channel. Try adding a second rule or a second
   channel (e.g. your own email address) through the forms.
4. Wait for a poll cycle (every 60s by default; pass
   `--ingestion.poll-interval-ms=10000` to speed this up for a demo) —
   the app polls the live USGS feed, and real earthquakes above your
   threshold will match.
5. Check <http://localhost:8025> for the email, and `/admin/deliveries`
   for both the email and Slack outcomes (Slack will show a failure
   unless you configured a real webhook — expected, see above).
6. Log in as the admin user and look at `/admin/events` (everything
   ingested), `/admin/deliveries` (every send attempt, success or
   failure, with the real error on failure), and `/admin/users` (every
   user's rules and channel *types* — never the raw webhook URL/email
   address; try viewing the page source and searching for your webhook
   URL to confirm it isn't there).

## How to add a new channel

This is the literal trace from `docs/04-review.md`'s extensibility
check, not an idealized version of it — a dummy `TeamsNotificationSender`
was walked through the real code without being built, and this is
exactly what it required:

1. Create `TeamsNotificationSender implements NotificationSender` in
   `delivery/`, annotated `@Component`.
2. Implement `type()` → `"teams"`, and `send(payload, config)` → POST to
   the channel's webhook, returning a `DeliveryResult` (never throw —
   catch your own exceptions, same as `SlackNotificationSender`/
   `EmailNotificationSender`).
3. That's the entire backend change. `Dispatcher` picks it up
   automatically via Spring's dependency injection; `Matcher` and the DB
   schema need zero changes (`channel_configs.channel_type` is a plain
   `VARCHAR`, not an enum/`CHECK` constraint, on purpose).
4. To let users configure it from the UI: add
   `<option value="teams">` to `rules.html`'s channel-type `<select>`.
5. Add a `"teams"` branch to `RuleController.validateChannelConfig()`
   (basic format validation) and to `createChannelConfig()`'s
   config-key mapping.
6. *(Optional but recommended)* Write a test mirroring
   `SlackNotificationSenderTest` — a plain embedded
   `com.sun.net.httpserver.HttpServer`, no new test dependency needed.

**6 steps, 1 new file + 2 edited files.** `docs/04-review.md` has the
full file-by-file trace and checks it against the plan's original
promise.

## All the docs

- [`CLAUDE.md`](CLAUDE.md) — the working rules this project was built under.
- [`docs/01-scope.md`](docs/01-scope.md) — what's in/out and why (Option A).
- [`docs/02-plan.md`](docs/02-plan.md) — architecture, data model, ADRs.
- [`docs/03-tasks.md`](docs/03-tasks.md) — the 24+1 task breakdown, each with its deviations.
- [`docs/04-review.md`](docs/04-review.md) — a post-build strict review against the brief.
- [`docs/ai-log.md`](docs/ai-log.md) — the full, unedited human/AI decision log.
- [`docs/AI-USAGE.md`](docs/AI-USAGE.md) — an honest account of how AI was used.
- [`docs/ai-sessions/`](docs/ai-sessions/) — exported raw session transcripts.
