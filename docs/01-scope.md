# 01 — Scope

## 1. Understanding of the problem

Users should be able to define alerts for categories of real-world events they
care about — breaking news, market moves, natural disasters — and be notified
when a matching event occurs. Notification must support at least two channels
(email, Slack) through an abstraction that lets more channels be added later
without reworking the core system. An admin needs a view into the system: likely
to see users, their alert rules, and notification activity/health. The system is
therefore three loosely coupled pieces — event ingestion, a rule/subscription
model deciding who gets notified about what, and pluggable delivery — plus an
admin surface over all three.

## 2. Ambiguities and open questions

| # | Question | Assumption if unanswered |
|---|---|---|
| 1 | What counts as "important"? Any new event in a category, or only ones crossing some severity/relevance threshold? | User-defined filters per alert (e.g. keyword, region, magnitude/price threshold) decide importance — the system doesn't infer importance itself. |
| 2 | Who are the users — public consumers, or an internal/team tool? | Small set of known users (take-home scale), self-service sign-up not required; a simple user record is enough. |
| 3 | How is an "alert" defined — one rule per category, or composable conditions (keyword + region + threshold)? | Start with one rule = one category + a small set of typed filter fields specific to that category (e.g. keyword for news, symbol+threshold for markets, region+min magnitude for disasters). |
| 4 | Real-time push vs. periodic digest? | Near-real-time: poll each source on a short interval (e.g. 1–5 min) and notify on new matching events as they're found. No digest batching. |
| 5 | Auth / multi-tenancy — real login, or a stand-in? | Minimal auth stand-in (e.g. a fixed set of seeded users / simple token), not a full identity system — not the point of the exercise. |
| 6 | Expected scale (users, alerts, events/day)? | Small (take-home demo scale): tens of users, low hundreds of alerts, tens to low hundreds of events/day. No need to design for high throughput. |
| 7 | Do event sources need to be live external APIs, or is simulated/mocked data acceptable? | A pluggable source interface with 1–2 real free/no-key APIs wired up, and the rest mockable — prioritizes demonstrating the architecture over broad live coverage. |
| 8 | What does "admin view" need to show — user/alert management, delivery logs, source health, or all three? | All three at a basic level: manage users & alerts, see recent notification activity (sent/failed), see source status (last poll, last event). |
| 9 | Should duplicate/overlapping events across sources be deduplicated? | Out of scope beyond simple per-source dedup (don't re-notify the same event twice from the same source). |
| 10 | Persistence — real database required, or is in-memory/file-based acceptable for a take-home? | Lightweight embedded persistence (e.g. SQLite) — durable enough to demo, no external DB service to stand up. (Will confirm before adding any specific DB dependency, per CLAUDE.md.) |

## 3. Scope options

### A) Minimal — buildable well in ~1 day

- **Features in:** one event source category wired to a real API (pick one, e.g.
  earthquakes), user can create/delete an alert rule (category + simple filter),
  one delivery channel working end-to-end (email OR Slack), a polling loop that
  detects new matching events and sends notifications, bare-bones admin page
  (list users, list alerts).
- **Features out:** second channel, market/news sources, dedup beyond
  same-event-id, auth beyond a seeded user list, notification history/logs UI.
- **Event sources:** USGS Earthquake GeoJSON feed (free, no API key, real-time) —
  the only one wired live.
- **Channels:** one of — email via a transactional provider's free tier, or a
  Slack incoming webhook (Slack webhook is simpler to demo with zero signup
  friction for a reviewer).
- **Admin features:** read-only list of users and their alert rules.
- **Rough effort:** ~1 day.
- **Main risks:** too thin to show the "flexible channel" and "admin" asks
  convincingly; reviewer may see it as a single-source script rather than a
  system.

### B) Balanced — solid take-home submission

- **Features in:** everything in A, plus a second event category (e.g. markets or
  news), both channels (email + Slack) via a shared `NotificationChannel`
  interface, per-user alert CRUD, admin view with notification history (sent /
  failed / last-checked-per-source), basic validation and error handling
  (failed sends logged, not silently dropped), seed data / demo script.
- **Features out:** real user registration/login flow, horizontal scaling
  concerns, retries/backoff policy beyond a simple one, a third channel
  implementation (just the interface proving it's pluggable), deduplication
  across sources.
- **Event sources:** USGS Earthquake feed (disasters) + one of — Alpha Vantage
  or Finnhub free tier (market moves, needs a free API key) or GDELT / NewsAPI
  free tier (breaking news).
- **Channels:** email (e.g. provider free tier such as Resend/SendGrid sandbox)
  + Slack incoming webhook, both behind one interface; a stub third channel
  (e.g. console/log channel) to prove extensibility without a real integration.
- **Admin features:** users, alerts, and a notification activity log/table;
  simple source health (last poll time, last event seen).
- **Rough effort:** ~2–3 days.
- **Main risks:** scope creep across two sources + two channels + admin in
  limited time; API key/signup friction for the market or news API eating time
  that should go to the core abstraction.

### C) Extended — production v1

- **Features in:** everything in B, plus: all three categories live (news,
  markets, disasters), proper auth (real accounts, sessions), richer alert
  composition (multiple conditions, AND/OR, per-alert quiet hours), retry
  queue with backoff and dead-letter handling for failed deliveries, rate
  limiting/batching to avoid notification floods on event storms, audit log,
  role-based admin access, horizontal scaling of the polling/worker layer,
  monitoring/alerting on the system itself.
- **Features out (for v1 still):** ML-based "importance" scoring, user-facing
  analytics dashboards, mobile push as a channel (though the interface should
  support adding it).
- **Event sources:** USGS (disasters), Alpha Vantage/Finnhub or a paid
  market-data feed (markets), NewsAPI/GDELT plus maybe a second news source for
  coverage (news).
- **Channels:** email, Slack, plus the interface proven out with a third real
  channel (e.g. SMS via Twilio, or webhook/PagerDuty-style integration).
- **Admin features:** full user/alert management, delivery logs with
  search/filter, source health dashboards, manual replay of failed
  notifications, role-based access control.
- **Rough effort:** multiple weeks, small team.
- **Main risks:** infra/ops burden (queueing, retries, scaling) dominates the
  timeline; far beyond what a take-home should attempt.

## 4. Recommendation

**Option B (Balanced).** It's the option that actually demonstrates the two
things the brief cares about most — a channel abstraction flexible enough for
"more channels later," and a real admin view — without the two things a take-home
can't afford: a second live source adding little signal over one, or production
concerns (auth, retries, scaling) that aren't what's being evaluated. A sits too
close to "one script, one channel" to prove extensibility; C spends most of its
effort on infrastructure that isn't the point of the exercise.

## 5. Deliberately out of scope (regardless of option chosen)

- Real user registration/login (OAuth, password reset, etc.)
- Horizontal scaling, queues, or distributed workers
- Deduplication/correlation of the same real-world event across multiple sources
- ML/NLP-based "importance" or relevance scoring
- Mobile push, SMS, or any channel beyond email/Slack (+ one stub to prove
  extensibility)
- Production observability (metrics, tracing, alerting on the system itself)
- Any paid API or infrastructure — only free tiers / no-key feeds, and only
  after checking in per CLAUDE.md's dependency rule

## Amendment — 2026-11-30

Channel scope for Option A is widened: **both Email and Slack are now built
end-to-end for real**, not one real implementation + one stub as originally
assumed above. This follows from the human-supplied tech stack (see
`docs/02-plan.md`), where Mailpit (local SMTP sink) and a Slack incoming
webhook make both channels cheap to wire up for real. Event-source scope is
unchanged — still one source (USGS earthquakes). This remains Option A, not a
move to Option B.
