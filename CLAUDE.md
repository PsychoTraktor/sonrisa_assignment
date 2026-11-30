# Project working conventions

This file governs how work on this take-home assignment proceeds. It exists so the
process — not just the final code — is legible to a reviewer.

## Phase discipline

Work strictly in this order. Never skip ahead to a later phase before the current
one's artifact exists and has been reviewed by the human:

1. **Scope** → `docs/01-scope.md`
2. **Plan** → `docs/02-plan.md`
3. **Tasks** → `docs/03-tasks.md`
4. **Implement** → code, one task at a time

All design artifacts live in `/docs`, numbered in the order above. Do not write
application code during the scope, plan, or tasks phases.

## AI log

After every meaningful step (a phase doc finished, a non-trivial decision made, a
task implemented), append an entry to `docs/ai-log.md`. Each entry records:

- date
- phase
- what the human asked
- what the AI proposed
- what the human decided
- anything the human changed or rejected in the AI's output

Entries are append-only, most recent last.

## Commits

Small commits, one per task (during the implement phase). Clear, conventional
commit messages.

## Dependencies and external services

Ask the human before introducing any new dependency, package, framework, or
external service (this includes specific email/Slack SDKs, hosting providers,
queues, databases, third-party APIs, etc.). This is a hard gate — do not add
these speculatively or "just to try."

## The brief

> We want users to be able to set up alerts so they get notified when something
> important happens in the world — like breaking news, market movements, natural
> disasters, that kind of thing. Should work for both email and Slack. Make it
> flexible enough that we can add more channels later. We need an admin view too.
