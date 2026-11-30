# AI Usage

Written for the reviewer, in my own voice, after the fact. I used Claude
Code (Claude Sonnet 5) for essentially all of the code and docs in this
repo. This page is my honest account of how that went — not a sales
pitch for the tool. The full, unedited record it's drawn from is
[`docs/ai-log.md`](ai-log.md); this page is my summary and interpretation
of that record, not a replacement for it.

## The workflow, and why

I set the rules before any design or code happened, in [`CLAUDE.md`](../CLAUDE.md):
work in phases — scope → plan → tasks → implement → review — never skip
ahead, log every meaningful decision, small commits, and ask before
adding a dependency. Each phase produced a numbered artifact in `docs/`:
[`01-scope.md`](01-scope.md), [`02-plan.md`](02-plan.md),
[`03-tasks.md`](03-tasks.md), and after implementation,
[`04-review.md`](04-review.md).

Why bother with this instead of just saying "build an alerting system"
and letting it go? Two reasons. First, a take-home is specifically being
evaluated on process, not just output — an AI that jumps straight to code
hides exactly the judgment calls a reviewer wants to see. Second, and
more practically: it worked. Having a written scope and plan I'd actually
agreed to meant that when I pushed back later (see below), I was pushing
back against a specific documented decision, not against a vague mental
model that had drifted. Breaking the plan into 24 small, independently-
testable tasks also meant each one got its own implement → test →
self-review → commit cycle, instead of one enormous diff I'd have had to
review all at once.

## Where it saved the most time

- **Boilerplate that's easy to get right once the design is settled.**
  JPA entities, repositories, Thymeleaf templates, Spring MVC
  controllers — once I'd approved the schema and the stack, generating
  this correctly and consistently was fast. This is the least
  interesting kind of time-saving but it was real and constant across
  all 24 tasks.
- **Turning the plan into a task list.** Going from `02-plan.md` to 24
  scoped tasks with acceptance criteria, ordered so something runnable
  existed after T-10, happened in one pass and held up well — I never
  had to reshuffle the milestone structure.
- **Catching real bugs by reading code, before running anything.** This
  is the one I didn't expect going in. Concretely: a `CHECK` constraint
  on `channel_type` that would have silently broken the "add a channel
  with no schema migration" promise before any channel but Slack/email
  existed (T-02); a JPA `@Enumerated` + `@Converter` conflict that would
  have stored uppercase enum names against a lowercase `CHECK` constraint
  (T-03); a record accessor name collision that failed the build outright
  (T-08); and — the one I'm most convinced mattered — the `LazyInitializationException`
  risk in the delivery-outcomes admin screen (T-17), caught by noticing
  `open-in-view: false` *before* writing a template that would have
  thrown at runtime for every admin who opened that page. None of these
  needed a test to fail first; they came from reading the code against
  the schema/contract and reasoning about what would actually happen.
- **The repetitive manual-verification loop.** Once Testcontainers
  turned out not to work in this environment (more below), the fallback
  was `docker compose up` + `curl`/`psql` checks against the real running
  app. Writing and running these quickly, across a dozen-plus tasks, is
  exactly the kind of repetitive-but-precise work I'd rather not do by
  hand every time.

## Where I overrode or corrected it

These are drawn directly from `ai-log.md`, not reconstructed from memory.

- **Scope: I picked the smaller option, not the recommended one.** The AI
  recommended Option B (Balanced) in `01-scope.md`. I chose Option A
  (Minimal) instead — one event source, narrower admin — via a direct
  question it asked rather than it picking for me. (`ai-log.md`,
  *Phase: Scope*)
- **The entire tech stack.** The AI's first plan draft proposed
  Node.js/TypeScript + Express + SQLite. I replaced all of it with my
  own stack — Java 21, Spring Boot, PostgreSQL, Thymeleaf, Testcontainers
  — and had it review *my* choice instead, which it did (no blocking
  concerns, a few close-call notes). This is the single largest override
  in the project, and it happened before a line of code existed.
  (`ai-log.md`, *Phase: Plan (revision — human-supplied stack)*)
- **Both channels real, not one real + one stubbed.** The plan's working
  assumption going into implementation was one channel built for real
  and one left as an interface-only stub. I overrode that — both email
  and Slack ended up fully implemented — because my stack (Mailpit +  a
  webhook) made both cheap, and the brief names both channels explicitly.
  (same entry)
- **Design decisions I made it ask about instead of deciding alone.** At
  T-09 (Dispatcher), with auto-pacing off, it stopped and asked me two
  things directly rather than guessing: how to verify Dispatcher given
  Testcontainers was blocked, and whether Dispatcher should loop over all
  of a user's channel configs or just one. I picked the more thorough
  option both times. (`ai-log.md`, *Task: T-09*)
- **A no-real-Slack-workspace substitution.** T-10's acceptance criterion
  literally wanted a message to land in a real Slack workspace. I don't
  have one it could use, so I had it ask, and I chose to substitute a
  local stub HTTP server over setting up a real workspace just to satisfy
  the letter of the criterion. (`ai-log.md`, *Task: T-10*)
- **The review's own fix forced a plan change, not me.** This one's worth
  including because it's not me overriding the AI — it's a case where
  the written acceptance criterion did the overriding for me. T-91's
  criterion demanded the seeding fix be "verified by a test, not just
  reasoning about `@Transactional`." That phrasing is what forced
  abandoning the obvious `@Transactional` fix (untestable by a plain mock
  in this setup) for a self-healing, per-piece-idempotent redesign
  instead. I didn't have to intervene — the criterion I'd approved
  already did. (`ai-log.md`, *Task: T-91*)

## What I verified manually, and how — and an honest caveat

Nearly every task past T-05 includes a real `docker compose up` +
`curl`/`psql` run against the actual app and a real Postgres, not just
mocked unit tests. Concretely: T-06's dedup was proven by restarting the
app against 276 already-ingested real USGS earthquakes and confirming
zero duplicates; T-12's multi-channel claim was proven by wiping the
database and watching 12 of 13 notifications get two independent,
correctly-outcomed delivery attempts (the 13th just got caught mid-send
by my own timeout, not a bug); T-18's redaction claim was proven by
grepping the real rendered HTML for the real seeded secret and finding
nothing; T-91's seeding fix was proven by manually reproducing the exact
broken database state and watching it self-heal on the next boot.

**The caveat:** I need to be honest that essentially all of this manual
verification was executed by the AI itself — inside its own tool calls,
reported back to me in chat — not independently reproduced by me outside
the session. I read the reported output and the `psql`/`curl` commands
used to produce it, and decided it was convincing, but I did not open a
second terminal and re-run these checks myself. That's a meaningfully
weaker form of verification than "I watched this happen independently,"
and a reviewer who wants real confidence should actually run the
commands in the README themselves, not just trust this document or the
ai-log.

## Limitations, and what I'd do differently

- **Testcontainers never worked, for the whole project.** Two separate
  environment issues — a Mockito/JDK 24 incompatibility, and a Docker
  Desktop npipe quirk on this Windows machine — meant the originally
  planned automated-integration-test strategy (`02-plan.md` §9) was
  never actually realized, from T-01 through to the end. Every
  "integration" test in this codebase is either a mocked unit test or
  the manual verification described above. `mvn test` genuinely runs
  without Docker today, which is convenient, but it also means there is
  no automated, CI-runnable proof that the dedup constraint, the
  multi-channel dispatch, or the redaction actually hold against a real
  database — only point-in-time manual evidence that they did, once,
  when I happened to check. If I were doing this again, I'd either fix
  the local Docker Desktop configuration before T-03 instead of
  deferring it repeatedly, or deliberately design the test strategy
  around a tool that doesn't need Testcontainers at all (e.g. a real
  embedded Postgres, or accepting a compose-dependent test profile from
  the start) rather than discovering the gap task by task.
- **M4 is incomplete.** T-19 (reliability edge-case tests beyond the
  happy path), T-21 (a dedicated Docker Compose finalization pass — the
  compose file has worked reliably throughout but was never revisited as
  its own task), T-22 (a dedicated security pass, as opposed to security
  being handled piecemeal inside T-14/T-18), and T-24 (a final close-out
  pass over the AI log) were never done as discrete tasks. T-20 (Slack
  contract tests against an embedded server) is largely already satisfied
  by `SlackNotificationSenderTest` from T-08, just never formally
  reviewed and ticked as its own line item. I'm naming these rather than
  letting the README imply the whole plan finished.
- **The channel/source abstractions are real but only proven with two
  data points.** `NotificationSender` and `EventSource` are designed to
  be extensible, and `04-review.md`'s extensibility check traced adding a
  third channel through the actual code rather than just asserting it's
  possible — but "proven with a trace" and "proven by actually building
  a second event source" are different strengths of evidence, and this
  project only ever built one event source (USGS earthquakes). The news/
  markets breadth gap from the original brief is a known, disclosed cut,
  not a surprise, but it does mean the *source* side of the extensibility
  story is less exercised than the *channel* side.
- **I accepted the AI's self-reported "no issues found" self-reviews at
  face value most of the time.** The self-review step did catch real
  bugs (listed above), which is genuine evidence it wasn't just
  theater — but I rarely independently re-read a diff after a "no issues
  found" verdict to check whether that was actually true. For a real
  production system I'd want a second, independent review pass (human or
  otherwise) on top of the AI's own self-review, not just the AI
  checking its own work and reporting back.
