# 04 — Review (Phase 5)

A strict-reviewer pass against the original brief and `docs/02-plan.md`,
after M1–M3 (T-01 through T-18). Written before any fixes; findings are
fixed afterward as T-9X tasks, logged the same way as every other task.

## 1. Brief compliance

> "We want users to be able to set up alerts so they get notified when
> something important happens in the world — like breaking news, market
> movements, natural disasters, that kind of thing. Should work for both
> email and Slack. Make it flexible enough that we can add more channels
> later. We need an admin view too."

| Requirement | Verdict | Evidence |
|---|---|---|
| Users can set up alerts | **Yes** | `RuleController`/`rules.html` (T-13), gated by real auth (T-14). Verified live: a rule created through the UI matched a real USGS event in the next poll cycle (T-13's ai-log entry). |
| "Breaking news, market movements, natural disasters" | **Partial** | Only one disaster sub-type (earthquakes, via USGS) is implemented. News and markets were never built. This is not an oversight — `01-scope.md` explicitly scoped Option A to one event source and named this exact trade-off up front, with the plan's `EventSource` interface designed so a second source is additive (T-05's deviation note). The category breadth gap is real; the extensibility story for closing it is real too. |
| Works for both email and Slack | **Yes** | `SlackNotificationSender` (T-08) and `EmailNotificationSender` (T-11), both proven against real endpoints (Mailpit's HTTP API, a stub/real Slack webhook), both independently and simultaneously (T-12: 12/13 notifications got exactly 2 independent delivery attempts in one real run). |
| Flexible enough for more channels later | **Yes, with a nuance** | See §2 below — a dummy third channel was actually traced through the real code, not just asserted. |
| Admin view | **Yes** | Three read-only screens: events (T-16), delivery outcomes (T-17), users/rules with secret redaction (T-18). All gated by `is_admin`, verified with a real second admin user against real Postgres each time. |

**Net:** the brief's channel/admin/extensibility asks are solidly met. The
"natural disasters etc." breadth ask is honestly only partially met —
that was a deliberate, disclosed scope cut (Option A), not a gap that was
missed.

## 2. Extensibility check — sketching a dummy third channel

Traced adding a `TeamsNotificationSender` (POSTs to a Teams incoming
webhook, same shape as Slack's) through the actual current code, without
writing it:

| File | Change | Why |
|---|---|---|
| `delivery/TeamsNotificationSender.java` | **New file.** Implements `NotificationSender`, `@Component`. | The whole point of the interface — Spring picks it up into the injected `List<NotificationSender>` automatically. |
| `delivery/Dispatcher.java` | **None.** | Resolves senders generically by `channel_type` via the injected list — confirmed by reading the file, not just asserting it. |
| `matching/Matcher.java` | **None.** | Matcher has no channel awareness at all. |
| DB schema (Flyway) | **None.** | `channel_configs.channel_type` is a plain `VARCHAR` with no `CHECK` constraint (deliberately — see T-02's deviation note fixing exactly this). |
| `web/RuleController.java` | **Edit.** `createChannelConfig`'s `"slack".equals(channelType) ? "webhookUrl" : "address"` ternary and `validateChannelConfig`'s if/else chain are both hardcoded to the two known types; a third type falls into the `else` branch and is rejected as "Unknown channel type." | Needed so a user could configure a Teams channel through the UI at all. |
| `templates/rules.html` | **Edit.** The channel-type `<select>` only offers `slack`/`email` as options. | Same reason. |

**Total: 1 new file + 2 edited files.** This matches the plan's own
explicit promise exactly — `02-plan.md` §4 says adding a channel means
"No change to Matcher, Dispatcher, or the DB schema," and *also* lists
"Add a config field in the (future) channel-setup UI" as step 4 of the
job. The UI touch was anticipated by the plan, not a surprise — **this
does not exceed what was promised**, so per this review's own trigger
condition, no fix is required here.

Worth naming as a smaller, separate rough edge (not a broken promise):
`RuleController` hardcodes per-channel-type validation/config-key logic
in two places with an `if/else` chain, rather than a pluggable
per-type strategy mirroring `CategoryFilterEvaluator`'s registry pattern
(T-07). For two channel types this is a reasonable, minimal choice; for a
fourth or fifth it would start to smell. Logged as a low-severity finding
below, not promoted to a fix, since the instruction to "fix it" was
specifically scoped to the plan's promise being exceeded, and it wasn't.

## 3. Findings, ranked by severity

### High

**H1 — `DemoDataSeeder` seeding is not atomic, and the idempotency check can't detect a partial failure.**
`seedDemoUser()` makes three separate `save()` calls (user, then alert
rule, then channel config), each its own transaction (Spring Data JPA's
default — the same fact `EventPoller` and `Dispatcher` rely on
*correctly* elsewhere). If the process is killed or crashes between the
first save and the other two — a scenario this review hit for real,
repeatedly, by design, while timing earlier tasks' manual verification
runs — the user row persists but the rule/channel rows don't. The
idempotency check at the top of `seedDemoUser()` only tests whether the
*user* exists; on the next boot it sees the user, logs "already seeded,
skipping," and permanently never creates the missing rule or channel.
The only recovery is manual DB surgery. No automated test exists for
this method at all (`seed/` has zero test coverage), so nothing would
catch a regression here either. **Fixed as T-91.**

### Medium

- **M1 — `EarthquakeFilterEvaluator.toDouble()` silently coerces a
  non-numeric value to `0.0`.** If `filters.get("minMagnitude")` or
  `payload.get("magnitude")` were ever anything other than a `Number`
  (e.g. a future bug stores it as a `String`), the rule would silently
  start matching *every* event (since `0.0 >= 0.0` always holds) instead
  of failing loudly. Not currently triggerable through any real code path
  — both write sites (`RuleController`, `DemoDataSeeder`) always store a
  `double` — but it's a defense-in-depth gap, not just a style nit: a
  silent wrong-match is worse than a loud failure here. Not fixed now
  (no live trigger, and "fail loudly instead" is a design call worth a
  deliberate choice, not a quick patch) — flagged for a future task.
- **M2 — No automated test for `DemoDataSeeder`.** Bundled into T-91
  alongside the atomicity fix, since they're the same file and the fix
  isn't trustworthy without a test proving it.
- **M3 — Scheduled poll/match/dispatch runs synchronously, single-threaded,
  and dispatch latency is real.** T-12 measured multi-second gaps between
  a Slack send and an email send for the *same* notification; a poll
  cycle with many matches dispatches them one at a time on the one
  scheduler thread before the next poll can start (`fixedDelay`). At
  demo scale this has never caused a problem. This is also squarely
  within what `01-scope.md` already named as deliberately out of scope
  ("horizontal scaling, queues, or distributed workers"), so it's logged
  here as a known, accepted limitation rather than promoted to a fix —
  but a "near-real-time" claim (`01-scope.md`'s own framing) is worth
  revisiting if event/notification volume ever grows.
- **M4 — `EventPoller`'s lookback resets on every restart.** `lastPolledAt`
  is in-memory only; any restart re-applies the 1-day initial lookback
  rather than resuming from the last real poll. A downtime gap longer
  than 24h would permanently miss older events. DB-level dedup makes this
  safe (no duplicates), just lossy for anything older than a day. Low
  likelihood at demo scale; not fixed now.

### Low / explicitly accepted (not new findings — restated for completeness)

- CSRF disabled, one static password shared by every seeded user, HTTP
  Basic over plain HTTP — all three are deliberate, explicitly documented
  simplifications from T-14, not oversights. Restated here because a
  "strict reviewer" pass should name them even when they're already on
  the record.
- No `README.md` yet — tracked separately as T-23, not a new gap.
- `RuleController`'s hardcoded two-channel-type logic (§2 above) — real,
  but not a broken promise; left as-is.
- Testcontainers has never worked in this environment (Mockito/JDK24 and
  Docker Desktop npipe issues, both logged extensively from T-01 onward).
  Every "integration test" in this project is therefore either a mocked
  unit test or a manual verification against real services — strong
  evidence, but not CI-automatable as it stands. This is the single
  biggest standing gap in the project's testing story, and it is not
  code-fixable from inside this repository; restating it here so it's
  visible in the review, not just scattered across nine tasks' ai-log
  entries.

## 4. What's being fixed now

Only **H1** meets the bar for an immediate fix — it's the only finding
that is (a) a genuine bug rather than a disclosed scope cut, and (b)
fixable with a contained, proportionate change. See T-91 in
`docs/03-tasks.md`.
