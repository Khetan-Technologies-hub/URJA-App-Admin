# [Content] Set up sports and their scoring buttons

Part of #1 · Extends #12

## Summary
Admins list the fest's sports and, for each one, define the score buttons a scorer will see (for example cricket +1, +2, +4, +6, Wide, Wicket; basketball +1, +2, +3). Scoring rules become data the admin controls, not code.

Spec: `docs/specification.md` §5.3 (sports), §4.2 (roles). **Spec change needed:** sports get a `scoring` definition (below).

## Scope
- **Who:** `owner` and `organiser`.
- **Sports list:** add, edit, enable/disable a sport (name, category, era link, icon), building on #12.
- **Counters per sport.** A counter is a number tracked per team.
  - Each counter has a key, a label and a display type: number, overs from balls (`18.2`), or games (`21-18, 12-10`).
  - One counter is the main score.
  - Examples:
    - Cricket: Runs (main), Wickets, Balls.
    - Basketball: Points (main).
    - Badminton: Points (main), Games.
- **Score buttons per sport.** Each button has a label, an optional short key for Desktop shortcuts, and one or more effects.
  - An effect is "counter ± N", for example Six = Runs +6, Balls +1.
  - Wide = Runs +1 (no ball added).
  - Wicket = Wickets +1, Balls +1.
  - Buttons apply to the team the scorer taps on.
- **Score text format:** a template that builds the `scoreA`/`scoreB` strings sent by `publishMatchUpdate`, e.g. `{runs}/{wickets} ({balls:overs})`. The text must stay ≤ 32 characters.
- **Live preview:** shows the scorer's board for the sport being edited, with test taps and Undo.
- **Validation in `sharedLogic`, with typed blocking reasons:**
  - unique counter keys
  - every effect names a known counter
  - one main counter
  - template renders within 32 characters for sample values
  - 1–12 buttons per sport
- **Server-confirmed save only.**
- **Starter presets:** cricket, football, hockey, basketball, kabaddi, kho-kho, badminton, wrestling and chess. The admin can copy one and edit it.

## Acceptance criteria
- [ ] An admin can create a sport with counters and buttons and save it; the saved definition comes back from the server unchanged.
- [ ] The scoring engine (apply button → new counters → score strings, Undo) is in `sharedLogic` and unit-tested with the starter presets.
- [ ] Invalid definitions cannot be saved, using the same shared rule the server enforces.
- [ ] Editing a sport while one of its matches is LIVE is blocked with a clear reason.
- [ ] Works on Android, iOS and Desktop.

## Architecture
- Follow `ARCHITECTURE.md` and KMP Architecture v2. Scoring definitions, engine and validation in `sharedLogic`; screens in `shared` using the design-system tokens and components.
- Design the setup screen with `ui-ux-pro-max`.
- Callables only through the shared Ktor client; no direct Firestore writes; never show a success the server did not confirm.

## Depends on
#4, #5. **Needs backend** (URJA Users repo): `sports/{sportId}.scoring` field, admin `upsertSport` callable with the same validation, and `matches.sportId` (📌 #85).

## Platforms
Android, iOS and Desktop.
