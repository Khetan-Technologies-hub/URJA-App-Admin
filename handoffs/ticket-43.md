# Handoff — Ticket #43

**Ticket:** #43 — [Content] Coordinator edits their sport's events and teams; remove scoring presets
**Branch:** `ticket-43-coordinator-content-no-presets`, three commits over `main`: `4b64a04`, `cfd5693`, `35a35ef`. The handoff commit comes after these. PR: https://github.com/Khetan-Technologies-hub/URJA-App-Admin/pull/48. Backend: URJA-App#156 (`upsertEvent` / `upsertTeam` allowed for a coordinator on their sport only).

## Summary

- A coordinator can open, create and edit the **events and teams of their own sports** under Content. The shared rule `CatalogState.mayEdit(session, kind, recordId)` decides this. Other roles are unchanged.
- `CatalogScreen` checks the rule when it shows a record. A record outside the coordinator's sports never opens in the editor. The check runs again once the catalogue loads.
- The **scoring presets are removed**. `ScoringPresets` is gone. A sport without saved scoring starts blank, and the owner sets its buttons.
- A blank sport cannot be saved. Tapping Save shows the fix banner and sends nothing.
- Tests that relied on presets now build their own definitions.
- `ARCHITECTURE.md`, `docs/specification.md` and a note at the top of `handoffs/ticket-19.md` are updated.

## Files changed

- **Shared edit rule** (`sharedLogic/.../matches/FixtureFilter.kt`): `CatalogState.mayEdit` returns `false` for a coordinator on any kind other than events and teams, and for a record outside their sports. It returns `true` for every other role. The server still checks every write.
- **Catalogue screen** (`shared/.../ui/content/CatalogScreen.kt`): `shownEditing` opens a record only if `mayEdit` allows it. A new record (`""`) is always allowed. Nothing is blocked before the catalogue loads.
- **Scoring** (`sharedLogic/.../scoring/ScoringPresets.kt` deleted, `ScoringStarts.kt` added):
  - `ScoringStartSource` is `{STORED, BLANK}`.
  - `ScoringStarts.startFor(stored)` returns the saved definition or the blank start. The `sportId` parameter is dropped.
  - `EffectText` is kept.
- **Scoring screen** (`shared/.../ui/content/ScoringScreen.kt`): the preset chips and the preset notice are removed. The blank notice stays, with new wording.
- **Strings** (`sharedLogic/.../i18n/Strings.kt`, `EnglishStrings.kt`): `scoring_presets`, `scoring_preset_hint` and `scoring_start_preset` are removed. `scoring_start_blank` is reworded.
- **Comment** (`shared/.../ui/matches/ScoreboardPanel.kt`): one line changed.
- **Tests:**
  - `sharedLogic` `FixtureFilterTest.kt`, `CatalogTest.kt`, `ScoringTest.kt`, `ScorerBoardTest.kt`.
  - New `sharedLogic/src/commonTest/.../scoring/TestScoring.kt` holds the cricket, basketball and chess definitions the tests use.
  - `desktopApp`: `ScoringScreenUiTest.kt`, `CatalogScreenUiTest.kt`, `ScoreboardSnapshotTest.kt`, `ScorerPortalUiTest.kt`.
  - New `desktopApp/src/test/.../TestCricket.kt` is an exact copy of the old cricket preset, so the snapshots do not change.
- **Docs:** `ARCHITECTURE.md` (presets replaced by the blank start, and an Editing (#43) note), `docs/specification.md` (preset wording removed), `handoffs/ticket-19.md` (a note at the top that presets were removed by #43).

## How to test

1. `git checkout ticket-43-coordinator-content-no-presets`
2. Run the tests:
   `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`
   Reported after the review fixes: `:sharedLogic:jvmTest` 206 pass, `:sharedLogic:testAndroidHostTest` 202 pass, `:shared:jvmTest` 8 pass, `:shared:testAndroidHostTest` 8 pass, `:desktopApp:test` 48 pass, `:androidApp:assembleDebug` builds. 0 failures. There is no lint task in this repo. iOS was not built (Windows machine).
3. Check that no preset data is left: `git grep -n -i preset` shows only comments, test names, local variable names and the historical ticket-19 handoff.
4. Run the emulator check (not done yet, see Open questions):
   - In URJA Users, on a clean tree, run `firebase emulators:start --only auth,firestore,functions --project demo-urja-admin`.
   - Assign a coordinator one sport.
   - Sign in on the desktop app as that coordinator.
   - Create and edit an event and a team in their sport. Both save.
   - Try a record in another sport. The banner "You don't coordinate this sport" appears.
5. Open Content → Scoring on a sport with no saved scoring. Confirm there are no presets, and that Save shows the fix banner and sends nothing.

## Acceptance criteria

- [ ] **A coordinator creates and edits events and teams for their sport only, against the emulator; other sports are refused and the app explains: partly met.** The rule is in `FixtureFilter.kt` and unit-tested. `CatalogScreen` uses it. The server refusal `SPORT_NOT_COORDINATED` is shown on the form. No emulator run was done.
- [x] **Content → Scoring offers no presets; a sport without scoring starts blank and cannot be saved until it has buttons: met.** `ScoringStarts.startFor` returns the blank start. `ScoringScreenUiTest.aBlankSportCannotBeSavedAndOffersNoPresets` checks both.
- [x] **No preset data remains in the admin app's code: met.** `ScoringPresets` is deleted, and the grep in step 3 finds no preset data. The backend `functions/src/scoringPresets.ts` is outside this repo (see Open questions).
- [ ] **Shared rules unit-tested; UI standards met: partly met.**
  - Met: `mayEdit` and the blank start have unit tests.
  - Not verified: light and dark themes, the smallest phone, the largest font scale, and a Desktop window. See Open questions.

## Deviations / decisions

- **A blank sport keeps Save enabled.** Tapping Save shows the fix banner and sends nothing. Reason: this is the pattern from #19. The save is not disabled.
- **The test fixtures are local to the tests.** `TestScoring` and `TestCricket` hold the definitions the tests need. Reason: the app ships no presets (#43). `TestCricket` copies the old cricket preset exactly, so the snapshots do not change.
- **`ScoringStarts.startFor` drops its `sportId` parameter.** Reason: nothing reads it after the presets go.

## Open questions / follow-ups

- **Not verified:**
  - a run against the emulator: the tester did not start it, because the emulator ports were held by a process it did not start, and URJA Users has uncommitted changes;
  - a visual check of Content → Scoring in light and dark, on the smallest phone, and at the largest font scale;
  - iOS (no Mac).
- **Known nit:** if the refresh after a coordinator creates an event fails, the form hides after a confirmed save.
- **Issue #43 still has the `blocked` label.**
- **Backend preset file:** `functions/src/scoringPresets.ts` is out of scope here. It is tracked in URJA-App#157.
- **Status:** PR #48 is open and not merged. It needs the emulator run and the visual check before merge.
