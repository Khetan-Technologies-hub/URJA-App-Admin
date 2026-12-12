# URJA Admin — CLAUDE.md

Architecture and conventions: see `ARCHITECTURE.md` and `README.md`.

## Delegation Rule — the main agent never does the work itself
Every task given in this project — code, bug fix, review, test, docs, research, git — is done by a subagent, never by the main conversation. The main agent only:
1. Reads just enough to understand the request and write the brief.
2. Picks the subagent whose specialty matches the task (table below) and the cheapest model that can do it well.
3. Hands it a complete brief: goal, files/area, constraints from this CLAUDE.md, and what "done" looks like.
4. Checks the result (reads the diff / output) and reports to the user when the task is complete: what was done, by which agent and model, and anything not verified.

Independent pieces go to separate subagents in parallel; dependent pieces run in order.

### Which subagent
| Task | Subagent type |
|------|---------------|
| Finding code, answering "where/how does X work" | `Explore` |
| Kotlin Multiplatform / Compose / Android / iOS features and fixes | `Mobile App Builder` |
| Small, surgical bug fixes | `Minimal Change Engineer` |
| Screen layout, visual polish, design tokens | `UI Designer` |
| Firebase / Cloud Functions / backend, data model | `Backend Architect` |
| Unit / UI / end-to-end tests | `Test Automation Engineer` |
| Reviewing a diff or PR | `Code Reviewer` |
| Security-sensitive changes (auth, rules, secrets) | `Application Security Engineer` |
| Planning a multi-step feature | `Plan` |
| Docs, handoffs, READMEs | `Technical Writer` |
| Branches, commits, PRs | `Git Workflow Master` |
| Builds, CI, Gradle, release signing | `DevOps Automator` / `Mobile Release Engineer` |
| Anything else | `general-purpose` |

### Which model (cheapest that does the job without loss of quality)
- `haiku` — searching, reading, summarizing, renames, one-file mechanical edits, running builds/tests and reporting output, docs, git chores.
- `sonnet` — default for normal feature work, bug fixes across a few files, tests, code review.
- `opus` — only for architecture decisions, hard multi-module debugging, or after a `sonnet` attempt failed. Say why in the brief.

If a cheaper model's result is wrong or incomplete, re-run that task one tier up rather than patching it in the main conversation.

### Ticket pipeline — every GitHub ticket
Builder, Reviewer and Tester are three separate agents. The main agent verifies every claim against the real diff or output.
1. **Explore & plan** — `Explore` maps the code; `Plan` lists affected files, dependencies, risks and steps.
2. **Build** — the Builder implements the whole ticket, runs build, lint and tests, commits to a `<backlog-id>-<short-name>` branch, pushes, and opens a PR into `main` linked to the ticket.
3. **Review** — a different `Code Reviewer` inspects the actual PR (architecture, security, performance, quality, edge cases, missing requirements). It never edits code. Findings go back to the Builder, who fixes them on the same PR; review repeats until approved.
4. **Test** — after approval, an independent `Test Automation Engineer` runs tests, build and lint, checks each acceptance criterion, edge cases and regressions, and reports bugs with repro steps. It never fixes them. Bugs go to the Builder → Reviewer re-checks → Tester re-tests, until clean.
5. **Done** only when the PR is open, review passed with all findings resolved, builds and tests pass, independent testing passed, and no blocking bug remains.

Never push to `main` and never merge without the user's explicit permission. If subagents are unavailable, say so instead of doing the work in the main conversation.

**Report before starting:** task breakdown, agents, models.
**Report when done:** ticket #, Builder, Reviewer, Tester, branch, PR URL, files changed, review results, test results, remaining issues, final status.
