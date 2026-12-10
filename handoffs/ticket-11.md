# Handoff — Ticket #11

**Ticket:** #11 — [Schedule] Create, edit and import fixtures
**Branch:** `ticket-11-fixtures`, rebased onto `main` (the stack #27–#32 is merged).
**Backend:** Khetan-Technologies-hub/URJA-App#143 (ticket URJA-App#97, **merged**): `upsertFixture`, `importFixtures` and `getAdminMatches`.
**Note:** #11 was closed on 10 Dec 2026 and replaced by #41 (coordinator schedules their sport's matches). This PR delivers #11's scope; #41's coordinator rules and the #39 design are not in it (see "Not done").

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
- The **Matches** list already loads `getAdminMatches` on `main`; this PR adds the catalogue links it returns (`eventId`, team IDs, length, sample flag).

## Files changed

**Shared logic**
- `fixtures/Fixtures.kt` (new):
  - `FixtureDraft` (IST date/time → ISO with `+05:30`; `from(match)` shows IST whatever the device zone) and `BonusDraft`;
  - `FixtureBlockReason` (local plus server reasons) and `FixtureRules` (`validate`, `fields`, `payload` of changed fields, `playerOptions`);
  - `FixtureCsv` (`split` with quotes, `parse` → rows or per-line errors);
  - `FixtureRepository` / `CallableFixtureRepository`;
  - `FixtureEditStore` (save; `dryRun`; `commitImport` only after a valid dry run of the same rows);
  - `isEditable`.
- `model/AdminMatch.kt`, `matches/AdminMatchMapper.kt`: `published`, `eventId`, `teamAId`, `teamBId`, `durationMinutes`, `isSample`.
- `matches/IstTime.kt`: `isoDate`, `clock24`.
- `navigation/Section.kt`: `ContentPage.FIXTURES`. `auth/AdminServices.kt`: `fixtureWrites`. `i18n/*`: 82 keys.

**Shared UI**
- `ui/content/FixturesAdminScreen.kt` (new): list, form (link chips, toggles, questions) and import panel.
- `ui/content/ContentScreen.kt`, `ui/shell/AppShell.kt`, `ui/auth/AuthGate.kt`, `App.kt`: wiring.

**Tests**
- `sharedLogic/.../fixtures/FixturesTest.kt` (11 tests):
  - a valid fixture and its IST kickoff and question payload;
  - every rule's reason;
  - the edit payload is changed fields only, with IST round trip and editability;
  - player options;
  - CSV (quotes, optional columns, unreadable rows, missing header);
  - import never commits without a valid dry run of the same rows;
  - a server clash shows its reason.
- `matches/FixturesLoadingTest.kt`: `getAdminMatches` returns drafts and catalogue IDs.
- `desktopApp/.../FixturesAdminUiTest.kt`: create a fixture through the form (checks the IST kickoff and pre-filled venue), then import CSV via dry run and commit.

**Docs:** `ARCHITECTURE.md` "Fixtures (ticket #11)".

## How to test

1. `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass.
2. Manual, with URJA-App `main` (#143 is merged), `seed:catalog`, and an organiser on Desktop:
   - Content → Fixtures → New fixture; save. Then publish it and see it under Matches.
   - Create a second fixture at the same venue and time: "The venue is already booked at that time."
   - Import CSV with two rows, check, then import.

## Acceptance criteria

- [x] **Created fixtures appear in `getMatches` with valid labels and `kickoffAt`.** Checked on the backend: URJA-App `functions/test/fixtures.test.ts` ("a created fixture derives its labels, stays a draft, then appears in getMatches once published") passes on the Firestore and Auth emulators, using the same `kickoffAt` form the app sends (`2027-02-18T19:30:00+05:30`). The app itself was **not** run end to end against the emulators.
- [x] **Validation rules are shared with typed blocking reasons and unit-tested.** `FixtureRules` / `FixtureBlockReason`, `FixturesTest`. CSV read errors are typed too (`CsvRowProblem`).
- [x] **Import never commits without the dry run being confirmed.** `commitImport` sends only the rows the valid dry run checked, and only while they're still the rows read (tested, including a second check while one is running). The server re-checks on commit.

## Review fixes (Manager review of PR #33)

1. **Platform:** `FixtureEditStore` is built in `AuthGate` with the app's `AdminPlatform`; iOS writes are no longer sent as Android.
2. **Dry-run guard:** compares the actual rows, not the row count; a check can't start while another request runs.
3. **Old messages:** opening a form clears the last save and refusal; `clearImport` clears the import error, and a bad header has its own flag.
4. **Success only when confirmed:** `save` returns `FixtureSaveOutcome`; the form navigates only on `saved`.
5. **Rotation:** view and form survive rotation and process death.
6. **Strings:** CSV row errors, the required mark and the list separator go through `Strings`.
7. Reuses the shared `Flag` from the catalogue screen; drops a stale comment.

## Deviations / decisions (made without the Manager)

1. **No "assigned scorers" field.** Scorers are per sport (Manager decision, #20/#114).
2. **CSV is pasted, not picked from a file.** File pickers differ on each platform. Pasting from a spreadsheet works everywhere and best on Desktop; the screen says so. Phones can use it too, but it's not ideal there.
3. **Bonus questions aren't in the CSV**; add them in the form after import. A CSV can't hold a list of questions with options cleanly.
4. **Date and time are typed** (`YYYY-MM-DD`, `HH:mm` IST) rather than picked; there's no shared date picker yet.
5. **Length in minutes** (default 120) is sent for the server's clash check.
6. **Form state is saveable** (view and draft), so rotation or process death keeps it.

## Not done

- **#41's additions:** coordinator role and sport limits, `SPORT_NOT_COORDINATED`, retiring `organiser`, and the #39 redesign. They need #39, #40 and URJA-App#156 first.
- **iOS:** not built or run (no Mac).
- **App against the emulators:** not run end to end; only the backend's own emulator tests.

## Open questions

- Is a file picker needed for CSV on Desktop (a native dialog per platform)?
- Should questions be importable (e.g. a second CSV, or JSON)?
- iOS: not built or run (no Mac).
