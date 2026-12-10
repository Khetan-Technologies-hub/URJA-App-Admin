# Handoff — Ticket #21

**Ticket:** #21 — [Matches] Scorer portal: live scoreboard with the sport's score buttons
**Branch:** `ticket-21-scorer-portal`, based on `main` (#27–#30 and #38 are merged, and `main` is merged in).
**Backend:** Khetan-Technologies-hub/URJA-App#141 (**merged**), including `getScoringDefinitions`, added for this ticket because sport organisers can't call `listCatalog`. URJA-App#97 (`getAdminMatches`) and #98 (`notify`) are merged too.

The per-sport role shows as **Sport organiser** since #38; this handoff says "scorer" for the person scoring at the ground.

## Summary

Opening a match whose sport has score buttons now shows the **scoreboard**: a side pane on wide Desktop windows, a bottom sheet elsewhere.

- **Both teams**, each with its formatted score and the sport's buttons (at least 48 dp). Each button shows its keyboard key.
- **Desktop keys:** a button's key scores for the first team, and Shift+key for the second.
- **Taps apply at once** and are sent in order, one request at a time. Taps made meanwhile show as "N waiting to send…".
- **The server-confirmed score** is shown separately, with its time ("Server confirmed … at …").
- **On failure**, that line turns stale, the queue stops, and **Retry** sends the waiting scores. Every request carries absolute scores, so retrying can't double-count.
- **Undo last** drops a tap that hasn't been sent; for a tap already sent, it sends a correcting update.
- **Start match** (UPCOMING → LIVE) with #7's confirmation. While live, a notice says score updates don't push (only Start match does).
- **Resuming a live match:** the board reads the current score back into counters with the sport's template (e.g. "100/2 (10.0)"). If the score can't be read, taps are blocked until the scorer taps **Count from 0**, so a score is never overwritten by accident.

Sports without buttons keep #7's free-text score form. Scorers see only their sports' fixtures (#20).

## Files changed

**Shared logic — `sharedLogic/.../scoring/`**
- `ScoringEngine.kt`: `parse(template, text)` turns a score back into counters, including overs.
- `ScorerBoardStore.kt` (new):
  - `SportScoring`, `ScoringDefinitionsRepository` / `CallableScoringDefinitionsRepository` (`getScoringDefinitions`);
  - `scoringFor(match, sports)`, matching by `sportId` only;
  - `PendingScore`, `ConfirmedScore`, `ScorerBoardState`, `TapBlock`, and `ScorerBoardStore`: tap → queue → ordered sends; undo; retry; start; resume or confirm zero;
  - `ScoringDefinitionsStore` and `DefinitionsState`.
- `auth/AdminServices.kt`: `scoringDefinitions`. `i18n/*`: 5 `portal_*` keys.

**Shared UI**
- `ui/matches/ScoreboardPanel.kt` (new): `ScoreboardPanel` (key handling with `onPreviewKeyEvent`, polite live regions for the confirmed line and the pending count) and `ScoreboardSheet`.
- `ui/matches/MatchesScreen.kt`: loads definitions and opens the scoreboard when the match's sport has one; otherwise #7's panel.
- `ui/shell/AppShell.kt`, `ui/auth/AuthGate.kt`, `App.kt`: a `ScoringDefinitionsStore` for roles that can update matches.

**Tests**
- `sharedLogic/.../scoring/ScorerBoardTest.kt` (8 tests):
  - scores parse back into counters, for every preset;
  - each tap sends one update, in order;
  - taps during a request queue, and Undo drops an unsent tap;
  - Undo of a sent tap sends a correction;
  - a failure stops the queue and keeps the confirmed score; Retry sends each waiting score once;
  - resume from a live score, or confirm counting from zero;
  - start then score;
  - definition lookup by ID, then name.
- `desktopApp/.../ScorerPortalUiTest.kt`: a scorer opens their live cricket match in the real Matches screen, then:
  - taps 4 (continuing from 100/2);
  - presses the 6 key and Shift+W;
  - undoes;
  - the server receives exactly four updates, in order.

**Docs:** `ARCHITECTURE.md` "Scorer portal (ticket #21)".

## How to test

1. `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass.
2. Manual, with URJA Users `main` and the emulators running:
   - `seed:catalog` (presets) and `seed:matches`.
   - Assign yourself cricket as a scorer (#20) and sign in on Desktop.
   - Open a cricket fixture, Start, then score with the mouse and keys.
   - Stop the Functions emulator, tap: the queue waits and the confirmed score turns stale. Restart it and tap Retry.

## Acceptance criteria

- [x] **A scorer sees and can score only matches of their assigned sports.** Met through #20's `visibleTo`/`sportsScorableBy` (fixtures now come from `getAdminMatches` with `sportId`) and the server check, and `getScoringDefinitions` returns only their sports.
- [x] **Buttons match the sport's saved definition; changing it between matches changes the board.** Met: the board is built from the definition loaded at session start. A change takes effect after the next sign-in or app restart; see decision 3.
- [x] **Each tap is exactly one server update; a double tap or retry never double-counts; a failure never looks like success.** Met (tests): absolute scores, one in flight at a time, stale after failure.
- [x] **Undo and queued taps are shared logic with tests.** Met.
- [x] **Desktop shortcuts work; touch targets ≥ 48 dp on Android and iOS.** Met: shortcuts are tested on Desktop, and buttons have a 48 dp minimum.
- [ ] **Works on Android, iOS and Desktop against the emulator.** Desktop is tested with a fake server and Android builds; not run against the emulator; **iOS is not built** (no Mac).

## Deviations / decisions (made without the Manager)

1. **New backend callable `getScoringDefinitions`**, pushed to URJA-App#141. Scorers had no way to read their buttons.
2. **Definitions are matched by `sportId` only** (review fix). A fixture with no sport set gets no scoreboard rather than a guess by name.
3. **Loaded definitions are kept for the session.** A changed definition reaches the board after the app restarts or the scorer signs in again. Scoring changes are blocked during live matches anyway (#19). A *failed* load is retried whenever a match is opened, and has a Retry button.
4. **Resuming parses the live score with the template.** If it can't be parsed (for example, typed by hand before buttons existed), the scorer must choose **Count from 0**, which overwrites the score with the next tap.
5. **The queue sends every tap**, not only the latest score, as the ticket asks ("each tap results in exactly one server update"). None of them push: since URJA-App#98 the server pushes a score only when asked (`notify: true`), and the app never asks.
6. Finalise is #8; streaming is out of scope.

## Review fixes (Gate 2)

- **A failed buttons load no longer falls back to free text.** While the buttons are loading or failed, the match shows "Couldn't load this sport's score buttons" with **Retry**; opening a match also retries.
- **Undo after a failed send queues a correction**, as the send may have reached the server (`PendingScore.attempted`). Before, it dropped the tap and could leave the server's score different from the board's.
- **Push notice corrected:** score updates don't push; only Start match does (the #7 text said every update pushed).
- **No matching by sport name**; `sportId` only.
- **Shortcuts use the physical key**, so Shift+6 (which types "^") scores 6 for the second team; the number pad works too.
- **The live score shows as confirmed** when the board opens, with when it was loaded.
- **Closing with unsent scores asks first**; swiping the sheet away is blocked then.
- Merged `main`; the i18n conflict kept both sides' keys. `ScorerPortalUiTest`'s match now has `sportId`.
- Tests: `ScorerBoardTest` 11 (adds Undo after failure, confirmed-on-open, retrying a failed load); `ScorerPortalUiTest` 2 (adds Shift+digit, NumPad and the failed-load Retry).

## Open questions

- Should fans get a push for some score changes (for example a wicket or the final over)? That would need a "Notify fans" option sending `notify: true`.
- Refresh definitions without a restart (a Refresh button), or keep load-once?
- iOS: not built or run (no Mac).
