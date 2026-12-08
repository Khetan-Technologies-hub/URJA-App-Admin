# Handoff — Ticket #11

**Ticket:** #11 — [Schedule] Create, edit and import fixtures
**Branch:** `ticket-11-fixtures`, **stacked on `ticket-14-fest-content`** (PR #32 → … → #27).
**Backend:** Khetan-Technologies-hub/URJA-App#143 (ticket URJA-App#97, open): `upsertFixture`, `importFixtures` and `getAdminMatches`.

## Summary

- **Content → Fixtures** lists every fixture with status, **Draft/Published** and **Sample** flags, sport, stage, day, IST time and venue.
- **New / edit form** (upcoming fixtures only):
  - event, team A and team B (limited to the event's teams), venue (pre-filled from the event);
  - fest day, date and kickoff time **in IST** (`YYYY-MM-DD`, 24-hour `HH:mm`), length in minutes;
  - stage, streamed and channel, published;
  - up to 5 **bonus questions** (kind, ID, points, prompt, 2–6 options one per line). For a top-performer question, **Fill options from team players** uses both teams' rosters.
  - Shared rules explain each problem before sending. The server's clash and lock refusals show their own messages: venue booked, team already playing, match started, fans already predicted.
  - A save shows only after the server confirms; the server sets the labels.
- **Import CSV:** paste CSV (header row; the required and optional columns are listed on screen), then **Check with the server** (dry run). It shows each row as new, changes, no change, or an error. **Import N fixtures** appears only after a valid dry run, and commits exactly those rows.
- The **Matches** list now loads `getAdminMatches`, so drafts and `sportId` (which #20's per-sport filter needs) arrive. It falls back to `getMatches` until #143 is deployed.

## Files changed

**Shared logic**
- `fixtures/Fixtures.kt` (new):
  - `FixtureDraft` (IST date/time → ISO with `+05:30`; `from(match)` shows IST whatever the device zone) and `BonusDraft`;
  - `FixtureBlockReason` (local plus server reasons) and `FixtureRules` (`validate`, `fields`, `payload` of changed fields, `playerOptions`);
  - `FixtureCsv` (`split` with quotes, `parse` → rows or per-line errors);
  - `FixtureRepository` / `CallableFixtureRepository`;
  - `FixtureEditStore` (save; `dryRun`; `commitImport` only after a valid dry run of the same rows);
  - `isEditable`.
- `matches/MatchRepository.kt`: `getAdminMatches`, with a `getMatches` fallback on NOT_FOUND.
- `model/AdminMatch.kt`, `matches/AdminMatchMapper.kt`: `published`, `eventId`, `teamAId`, `teamBId`, `durationMinutes`, `isSample`.
- `matches/IstTime.kt`: `isoDate`, `clock24`.
- `navigation/Section.kt`: `ContentPage.FIXTURES`. `auth/AdminServices.kt`: `fixtureWrites`. `i18n/*`: 82 keys.

**Shared UI**
- `ui/content/FixturesAdminScreen.kt` (new): list, form (link chips, toggles, questions) and import panel.
- `ui/content/ContentScreen.kt`, `ui/shell/AppShell.kt`, `ui/auth/AuthGate.kt`, `App.kt`: wiring.

**Tests**
- `sharedLogic/.../fixtures/FixturesTest.kt` (7 tests):
  - a valid fixture and its IST kickoff and question payload;
  - every rule's reason;
  - the edit payload is changed fields only, with IST round trip and editability;
  - player options;
  - CSV (quotes, optional columns, unreadable rows, missing header);
  - import never commits without a valid dry run of the same rows;
  - a server clash shows its reason.
- `matches/FixturesLoadingTest.kt`: `getAdminMatches` preferred (drafts, IDs); the existing tests run through the NOT_FOUND fallback.
- `desktopApp/.../FixturesAdminUiTest.kt`: create a fixture through the form (checks the IST kickoff and pre-filled venue), then import CSV via dry run and commit.

**Docs:** `ARCHITECTURE.md` "Fixtures (ticket #11)".

## How to test

1. `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass.
2. Manual, with URJA-App#143 checked out, `seed:catalog`, and an organiser on Desktop:
   - Content → Fixtures → New fixture; save. Then publish it and see it under Matches.
   - Create a second fixture at the same venue and time: "The venue is already booked at that time."
   - Import CSV with two rows, check, then import.

## Acceptance criteria

- [x] **Created fixtures appear in `getMatches` with valid labels and `kickoffAt`.** Met by the server (#143 derives labels; published fixtures appear). The app sends kickoff as ISO with the IST offset.
- [x] **Validation rules are shared with typed blocking reasons and unit-tested.** Met.
- [x] **Import never commits without the dry run being confirmed.** Met (`commitImport` guard, tested; the commit button appears only after a valid dry run).

## Deviations / decisions (made without the Manager)

1. **No "assigned scorers" field.** Scorers are per sport (Manager decision, #20/#114).
2. **CSV is pasted, not picked from a file.** File pickers differ on each platform. Pasting from a spreadsheet works everywhere and best on Desktop; the screen says so. Phones can use it too, but it's not ideal there.
3. **Bonus questions aren't in the CSV**; add them in the form after import. A CSV can't hold a list of questions with options cleanly.
4. **Date and time are typed** (`YYYY-MM-DD`, `HH:mm` IST) rather than picked; there's no shared date picker yet.
5. **Length in minutes** (default 120) is sent for the server's clash check.
6. **Matches now loads `getAdminMatches`** with a fallback, as #6's notes planned.
7. **Stacked on #14.**

## Open questions

- Is a file picker needed for CSV on Desktop (a native dialog per platform)?
- Should questions be importable (e.g. a second CSV, or JSON)?
- iOS: not built or run (no Mac).
