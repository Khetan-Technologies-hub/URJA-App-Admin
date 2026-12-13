# Handoff — Ticket #41

**Ticket:** #41 — [Schedule] Coordinator schedules their sport's matches
**Branch:** `ticket-41-coordinator-schedule`, four commits over `main`: `08afec0`, `8f37a19`, `6a3c24f`, `f37a29a`. The handoff commit comes after these. PR: https://github.com/Khetan-Technologies-hub/URJA-App-Admin/pull/49. Backend: URJA-App#156 (coordinator-scoped `upsertFixture` / `importFixtures`, `SPORT_NOT_COORDINATED`). Design: built to the approved #39 mockup "Schedule a match on Desktop".

## Summary

- A new top-level **Schedule** section (`Section.SCHEDULE`) replaces Content → Fixtures. The owner sees every sport's fixtures; a sports coordinator sees and edits only their own sports (`scheduleView`, `visibleTo`). Drafts are included, grouped by day.
- The fixture form creates and edits fixtures: event, team A and team B, venue, stage, kick-off (IST date and time pickers), fest day, length, streamed, draft/published, and bonus questions. A new fixture gets an ID generated from its event and stage (`m_<event>_<stage>`, numbered if taken).
- Server refusals are shown on the field they name (`FixtureRules.formField`, `FixtureEditState.fieldError`), or in a banner when no field matches. `SPORT_NOT_COORDINATED` is one of the typed reasons; it appears in the banner unless the server names a form field for it.
- A save that the server answered as an update of an existing fixture (`created == false` on a new form) shows a warning instead of "saved", so the user knows an existing match changed.
- CSV import on Desktop: the system file chooser (AWT `FileDialog`, `.csv` filter, 1 MB limit), a server dry run, a diff of the rows, and a commit button that is enabled only when the current rows equal the rows of a valid dry run (`canCommitImport`).
- On compact widths (phones) Schedule is opened from Matches, so the bottom bar keeps five or fewer items. Phone CSV import is deferred: the phone shows a view-only note.
- Validation and blocking reasons live in `sharedLogic` and are unit-tested. The Schedule UI is in `shared`, and the Desktop Compose tests cover the screen.

## Files changed

**Shared logic (`sharedLogic`)**
- `fixtures/Schedule.kt` (new): `ScheduleView` and `scheduleView()` pick a session's fixtures, catalogue and sport chips; the day heading and card text helpers; `findScheduleMatch` looks a fixture up among all loaded fixtures.
- `fixtures/Fixtures.kt`: `FixtureDraft` kick-off is built by `IstTime` (IST, `+05:30`) and gains picker helpers (`withDay`, `withTime`, `dateDay`). `FixtureRules` adds `formField`, `newId`, `withId`, `dayNumberOn`, the blank-fest-day and "date must be real" blocking reasons, and the `FixtureEditState` error helpers (`fieldError`, `questionError`, `bannerError`). `FixtureEditStore` adds `clearFieldError` and `savedAsNew`. `FixtureCsv.parse` strips a UTF-8 byte-order mark. `CsvFileTooLargeException` is added. `canCommitImport` and `mergedIntoExisting` are defined here.
- `matches/IstTime.kt`: IST date and time helpers (`isoAt`, `dayOfIsoDate`, `isoDateOfDay`, `clock24Of`, `formatWeekdayDate`, `kickoffParts`). Pure functions with no device zone.
- `navigation/Section.kt`: `SCHEDULE` added. The coordinator role gets Matches, Schedule and Content. `bottomBarSections` and `scheduleFromMatches` implement the phone layout. Content no longer lists Fixtures; the coordinator's Content pages are Events and Teams.
- `i18n/Strings.kt`, `i18n/EnglishStrings.kt`: Schedule, form, import and error strings.

**Shared UI (`shared`)**
- `ui/schedule/ScheduleScreen.kt` (new): list pane (day groups, cards, coordinator line, owner sport chips, empty state), compact and wide layouts, and the import and form targets.
- `ui/schedule/ScheduleForm.kt` (new): the fixture form, the kick-off field, bonus questions, the blank-fest-day rule, the saved and merged-save outcome.
- `ui/schedule/ScheduleImport.kt` (new): the CSV import panel (pick, dry run, row diff, confirm, commit).
- `ui/content/FixturesAdminScreen.kt` (deleted, 436 lines): replaced by the Schedule section.
- `ui/content/ContentScreen.kt`: the Fixtures page is removed from the Content list.
- `ui/shell/AppShell.kt`, `ui/shell/Navigation.kt`: Schedule on the rail, the bottom bar uses `bottomBarSections`, and on compact widths Matches shows a Schedule action.
- `ui/components/UrjaDropdownField.kt` (new): an M3 exposed dropdown styled like `UrjaTextField`, used for the pick-one fields.
- `ui/components/UrjaCard.kt`: `selected` parameter (2 dp primary border, `semantics.selected`) and `UrjaDashedCard` for empty states.
- `ui/theme/UrjaDimens.kt`: sizes for the selected border and the dashed outline.
- `ui/auth/AuthGate.kt`, `App.kt`: pass the CSV picker through, and open the Schedule section for the roles that have it (`canAccess(role, SCHEDULE)`).

**Desktop (`desktopApp`)**
- `src/main/.../main.kt`: `chooseCsv` (AWT `FileDialog`, reads on `Dispatchers.IO`, refuses files over 1 MB) passed to `App` as `pickCsv`.

**Tests**
- `sharedLogic/src/commonTest/.../fixtures/ScheduleTest.kt` (new, 25 tests): the IST kick-off round trip, the pickers, the blocking reasons, field and banner placement of refusals, the import commit gate, the coordinator and owner views, IDs and fest day, the BOM, the merged-save flag.
- `sharedLogic/src/commonTest/.../navigation/SectionVisibilityTest.kt` (13 tests): which roles see Schedule and the phone bottom-bar rule.
- `desktopApp/src/test/.../ScheduleUiTest.kt` (new, 11 tests): the coordinator's list and pickers, the owner's view, the import gate, the compact-width navigation, a stale import diff, the too-large file, the dropdown, and the blank fest day.
- `desktopApp/src/test/.../FixturesAdminUiTest.kt` (deleted, 133 lines): its cases moved to `ScheduleUiTest`.
- `desktopApp/src/test/.../ContentSnapshotTest.kt`: the Fixtures snapshot is replaced by `schedule` and `schedule-form` snapshots.

**Docs**
- `ARCHITECTURE.md`: a Schedule section, and the Content section's roles and pages updated.
- `docs/design-system.md`: a "Schedule (ticket #41)" section describing the layout built to the mockup.
- `docs/specification.md`: the fixture-creation step points to the Schedule section; the "scorer assigned" check is struck through as superseded by #42 (per-match organisers).

## How to test

**Automated (from the repo root, on the branch):**

```sh
sh gradlew :sharedLogic:allTests :shared:allTests :desktopApp:test :androidApp:assembleDebug :desktopApp:assemble --no-configuration-cache --continue --rerun-tasks
```

- `gradlew` is not executable in this repo, so run it with `sh`.
- The configuration cache must be off (`--no-configuration-cache`).
- Reported by the independent Tester at `f37a29a` (not re-run for this handoff): `sharedLogic` 691 tests, `shared` 24, `desktopApp` 58, 0 failures; `androidApp:assembleDebug` and `desktopApp:assemble` pass. The same run also passed with the JVM default zone set to America/New_York.
- Backend tests in the URJA Users repo (`../URJA Users`, `fixtures.test.js`, `coordinators.test.js`): 24 of 24 pass, including the `SPORT_NOT_COORDINATED` refusal and the coordinator-scoped `getAdminMatches`.
- `:androidApp:lintDebug` fails on `AndroidCurrentLocation.kt:29` (`InvalidFragmentVersionForActivityResult`). It also fails on `main` and is not from this PR.

**Manual (Desktop, against the emulators):**

1. In `../URJA Users`, start the emulators: auth on 9099, Firestore on 8080, functions on 5001 (`firebase.json`). Seed test data with the scripts in `functions/test-support` (for example `seed-matches.mjs`). The scripts refuse to run without emulator addresses.
2. Launch the Desktop app with the emulator settings `urja.authEmulatorUrl` and `urja.functionsEmulatorUrl` (read in `desktopApp/src/main/.../main.kt`, declared in `desktopApp/build.gradle.kts`).
3. Sign in as a sports coordinator. Schedule shows only that coordinator's sports, with the "you coordinate this sport" line.
4. Create a fixture in the coordinator's sport, then edit it and publish it. Check that the kick-off shows in IST and that the fest day is required.
5. Try another sport's event or a team from another event. The server refusal appears in the banner.
6. Try the date and time pickers on the kick-off field.
7. Import a CSV: pick a file, check the dry run and row diff, confirm the commit, and check that a commit is blocked until the dry run is valid.
8. Repeat step 4 in light and dark themes, and at the largest font scale.

## Acceptance criteria

- [ ] **A coordinator can create, edit and publish fixtures for their sport against the emulator; the server refuses other sports and the app shows why.** *Partly met.* Create, edit, publish and the refusal display are coded and covered by `ScheduleTest` and `ScheduleUiTest`. The refusal is a server answer, covered by the URJA Users tests (`SPORT_NOT_COORDINATED`). **Not verified:** the end-to-end emulator run with the Admin app signed in as a coordinator.
- [ ] **Every created fixture has its sport (from the event) and appears in `getAdminMatches` and, once published, the Users app.** *Not verified in this repo.* The sport comes from the event on the server. The coordinator-scoped `getAdminMatches` is covered by the URJA Users tests. The Users app showing a published fixture was not checked.
- [ ] **Kick-off is entered and shown in IST on every platform.** *Partly met.* IST helpers are in `IstTime` and `FixtureDraft`, and `ScheduleTest` checks that a kick-off is built in IST whatever the device zone. **Not verified:** the picker interaction on any platform, the phone layout, and iOS (no iOS build was run).
- [x] **Import never commits without a confirmed dry-run.** *Met.* `canCommitImport` requires a valid dry run whose rows equal the current rows. Covered by `ScheduleTest.importCannotCommitWithoutOrAfterChangingTheDryRun` and `ScheduleUiTest.anImportCannotBeCommittedBeforeAValidDryRunAndNeedsConfirming`.
- [ ] **Validation is shared, with typed blocking reasons and tests; UI standards met.** *Partly met.* Validation and typed reasons are in `sharedLogic` with unit tests. **Not verified:** light and dark themes, the smallest phone, the largest font scale, TalkBack, keyboard and rotation behaviour, and a Desktop window resize. The date and time pickers and the phone 2x-font layout of the Kick-off row were not checked on a device.

## Deviations / decisions

- **Mockup additions.** The mockup has no Fest day or Length fields. Both are added because the server requires them.
- **Generated match ID.** A new fixture's ID is `m_<event>_<stage>`, with a numbered suffix if taken. This replaces an ID field in the form. The event is in the ID so two sports' "Final" cannot collide.
- **Organisers not built.** The mockup's Match organisers section is not built; it is ticket #42.
- **Kept but not in the mockup.** Bonus questions and CSV import are kept from #11.
- **Phones.** Schedule sits inside Matches on compact widths, so the bottom bar stays at five or fewer items. This was a user decision ("Schedule under Matches"). The rail keeps Schedule as its own item. Phone CSV import is deferred and shows a view-only note.
- **Fest day.** A new fixture's fest day starts blank and the save is blocked without one (`aNewMatchStartsWithABlankFestDayAndCannotSaveWithoutOne`). Picking a kick-off date pre-fills the fest day from another fixture on the same IST day, if one exists (`FixtureRules.dayNumberOn`, used in `ScheduleForm`). The rule is still open; see below.
- **Sport dot.** The coordinator's sport dot uses the primary colour token.
- **Organiser role.** The retired `organiser` role still has Schedule access (`visibleSections`). This is kept until the Manager decides.

## Open questions / follow-ups

- **Fest-day rule (Manager).** Should the fest day be derived from the date and the fest start date, or stay manual? Today it starts blank and is required, and a date pick pre-fills it from same-day fixtures.
- **`organiser` role access (Manager).** Should the retired `organiser` role keep Schedule access? It does today.
- **Spec §6.2 strike (Manager).** Confirm the "scorer assigned" strike in `docs/specification.md`.
- **Backend (URJA-App#156).** Which `details.field` does a venue clash name? The form shows it under that field only if the name matches a form field.
- **Backend (URJA-App#156).** When a coordinator of one sport saves an ID that belongs to another sport's existing fixture, the server updates it. The client now warns when a "new" save is answered as an update (`created == false`). Should the server refuse this instead?
- **Phone CSV import.** Deferred; the phone shows a view-only note.
- **Pre-existing Android lint error.** `AndroidCurrentLocation.kt:29` fails `:androidApp:lintDebug` on `main` as well. Not part of this ticket.
- **Not verified.** The Admin app signed in as a coordinator against the emulator end-to-end; a fixture appearing in the Users app; the Desktop CSV file chooser run interactively; the M3 date and time picker interaction; the phone 2x-font Kick-off row; TalkBack, keyboard and rotation on a device; the iOS build.
