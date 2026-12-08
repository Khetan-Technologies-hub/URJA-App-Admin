# Handoff — Ticket #7

**Ticket:** #7 — [Matches] Start a match and post live scores
**Branch:** `ticket-7-start-match-live-scores` (base `main`)

## Summary

Organisers and scorers can now start an UPCOMING match and post live scores from the Matches
section. Tapping a fixture card opens a match panel: a side pane on wide Desktop windows and a
bottom sheet everywhere else.
- **Start match** asks for confirmation first, listing the effects: predictions lock, check-in
  opens, and every device gets a push.
- On a LIVE match, a score form posts both scores and warns that every update currently pushes to
  all users.

All the decisions live in `sharedLogic`:
- one shared score/start rule with typed blocking reasons;
- typed callable errors, which show the server's own message for refused transitions or scores;
- the `MatchUpdateStore` use case, which sends one request at a time, reports success only after
  the server confirms, keeps the last confirmed score (marked stale) after a failure, and refreshes
  the fixture list.

`MatchUpdateStore` is the piece the scorer portal (#21) is meant to reuse. The clock/detail field
stays hidden until URJA-App#98 lands.

## Files changed

**Shared logic — `sharedLogic/src/commonMain/.../`**
- `matches/ScoreRules.kt` (new) holds the one rule the UI and the use case share:
  - `validateStart` and `validateScoreUpdate`;
  - `StartBlockReason` and `ScoreBlockReason`, covering an empty score, a score over 32 characters after trimming, a match that isn't UPCOMING or LIVE, and a role that can't act;
  - `canUpdateMatches`, true for Owner, Organiser and Scorer.
- `matches/MatchUpdateError.kt` (new): `MatchUpdateError` maps callable statuses to typed reasons. `FAILED_PRECONDITION` and `INVALID_ARGUMENT` also carry the server's message. `MatchUpdateException` is the error the repository throws.
- `matches/MatchRepository.kt`: the new `MatchUpdateRepository` interface, implemented by `CallableMatchRepository`.
  - `startMatch` sends `{ matchId, status: "LIVE" }`.
  - `publishLiveScore` sends `{ matchId, status: "LIVE", scoreA, scoreB }`.
  - Both accept only the answer `{ matchId, status: "LIVE" }`; any other answer is reported as `UNKNOWN`, never as success.
- `matches/MatchUpdateStore.kt` (new) is the use case.
  - `MatchUpdateState` and `ConfirmedUpdate` describe what to show; `MatchUpdateOutcome` is the result of each call.
  - A `Mutex` means a call made while one is in flight returns `Ignored`.
  - `onConfirmed` is called after a confirmed update, outside the lock.
  - `withConfirmed` overlays a confirmed update on a fixture until a newer fixture list arrives.
- `auth/AdminServices.kt`: exposes `matchUpdates`, backed by the same `CallableMatchRepository` as `matches`.
- `i18n/Strings.kt`, `i18n/EnglishStrings.kt`: 31 `match_*` keys and their English text.

**Shared UI — `shared/src/commonMain/.../`**
- `ui/matches/MatchPanel.kt` (new) has three parts:
  - **`MatchPanel`:** a header with a close button, the current score, the confirmed or stale line, an error banner, then a section that depends on the match:
    - Upcoming: Start, with a `ConfirmationDialog` that stays locked while sending.
    - Live: the score form, with inline errors from the shared rule and Send-to-submit.
    - Completed, or a role that can't act: read-only text.
  - **`MatchPanelHost`:** connects the panel to a store, using the screen's coroutine scope.
  - **`MatchSheet`:** the bottom sheet, which can't be dismissed while a request is sending.
- `ui/matches/MatchesScreen.kt`:
  - takes `updates: MatchUpdateRepository?` and makes fixture cards clickable;
  - creates one `MatchUpdateStore` per opened match, whose `onConfirmed` refreshes the fixture list;
  - shows the side pane on `EXPANDED` width and the sheet otherwise.
- `ui/shell/AppShell.kt`, `ui/auth/AuthGate.kt`, `App.kt`: pass `services.matchUpdates` down to the screen.
- `ui/components/UrjaTextField.kt`: new optional `keyboardActions` parameter, used for Send-to-submit.
- `ui/theme/UrjaDimens.kt`: new token `matchPanelWidth` (400 dp).

**Tests**
- `sharedLogic/src/commonTest/.../matches/ScoreRulesTest.kt` (new, 7 tests):
  - valid scores;
  - empty or blank scores per team;
  - the 32-character limit after trimming;
  - LIVE-only scoring and role checks;
  - UPCOMING-only start;
  - which roles can act;
  - `withConfirmed`.
- `.../matches/MatchUpdateTest.kt` (new, 11 tests) runs against a Ktor `MockEngine`:
  - exact request bodies for start and score;
  - trimmed scores;
  - blocked input sends nothing;
  - invalid transition with the server's message;
  - status → reason mapping;
  - stale after a failure;
  - an unexpected answer is never success;
  - a double tap sends one request;
  - a failed refresh after confirmation;
  - an unconfigured build.
- `sharedLogic/src/jvmTest/.../matches/MatchUpdateEmulatorTest.kt` (new, opt-in) runs against the real Auth, Firestore and Functions emulators:
  - signs in as an organizer;
  - seeds an UPCOMING match;
  - starts it;
  - checks that a second start is refused with "Cannot transition…";
  - posts a score and reads it back via `getMatches`;
  - checks that the server refuses a 33-character or blank score and accepts 32 characters.

  It skips unless the `URJA_*_EMULATOR` variables are set.
- `desktopApp/src/test/.../MatchPanelUiTest.kt` (new, 2 tests) clicks through the real `MatchesScreen` and panel with Compose UI test:
  - opens a fixture and starts it through the confirmation dialog, then checks the "Started · server confirmed" line;
  - checks the LIVE form and its push warning, and that empty or 33-character scores show the shared rule's messages and disable **Post score**;
  - posts a score and sees it confirmed;
  - checks that a double click while an update is in flight sends one request.

  `againstFakeServer` always runs and also checks that a failure keeps the last confirmed score, labelled stale. `againstEmulator` runs the same clicks against the real `publishMatchUpdate` when the `URJA_*_EMULATOR` variables are set, then reads the match back from `getMatches`.
- `desktopApp/build.gradle.kts`, `gradle/libs.versions.toml`: test-only dependencies for that test: `compose-uiTest` and the Ktor client.
- `desktopApp/src/test/.../LayoutSnapshotTest.kt`: `matchPanel()` renders 6 snapshots: phone upcoming, phone live (confirmed), phone live at 2× font, phone stale + error, Desktop pane, and a viewer (read-only).

**Docs**
- `ARCHITECTURE.md`: a new "Match actions (ticket #7)" section. The "not built yet" line now names only finalise, notifications and streaming.
- `docs/design-system.md`: a new "Match panel (ticket #7)" section, from the `ui-ux-pro-max` pass.

## How to test

1. Unit tests, snapshots and the Android build:
   ```
   ./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug
   ```
   Snapshots are written to `desktopApp/build/layout-snapshots/match-panel-*.png`.
2. Emulator end to end. From the URJA Users repo, on its `main`:
   ```
   npm --prefix functions run build
   firebase emulators:start --only auth,firestore,functions --project demo-urja-admin
   ```
   Then from this repo:
   ```
   URJA_AUTH_EMULATOR=http://127.0.0.1:9099 URJA_FIRESTORE_EMULATOR=http://127.0.0.1:8080 URJA_FUNCTIONS_EMULATOR=http://127.0.0.1:5001 ./gradlew :sharedLogic:jvmTest --tests "*MatchUpdateEmulatorTest*" --rerun
   ```
   Check that `TEST-*MatchUpdateEmulatorTest.xml` doesn't print "skipped". With the same variables set, run
   `./gradlew :desktopApp:test --tests "*MatchPanelUiTest*" --rerun` to click through the panel against the emulator.
3. Optional, by hand in the app, with the emulator set up as in the ticket #6 handoff (local.properties, seeded matches, owner role):
   - **Start:** tap an Upcoming card, then **Start match**. Read the dialog and confirm. The panel shows "Started · server confirmed at …" and the card becomes Live after the refresh.
   - **Score:** on a Live card, change both scores and press **Post score** or Enter. "Server confirmed A – B at …" appears and the card updates.
   - **Validation:** clear a score, or type 33 characters. The field shows its error and **Post score** is disabled.
   - **Double tap:** tap **Post score** twice quickly. The emulator log shows one `publishMatchUpdate` call.
   - **Failure:** stop the Functions emulator and post a score. The panel keeps "Last confirmed …" as stale and shows "Couldn't reach the server…".
   - **Wrong state:** open the same Upcoming match on two clients and start it from both. The second shows the refusal and the server's "Cannot transition…" message.

## Acceptance criteria

- [x] **UPCOMING → LIVE and LIVE score updates work against the emulator; invalid transitions show the server's message.** Met at the logic level.
  - `MatchUpdateEmulatorTest` passed against an export of URJA Users `origin/main` (`publishMatchUpdate` and `getMatches`) running in the Auth, Firestore and Functions emulators. It covered the start, a refused second start carrying the server's "Cannot transition…" text, and a confirmed score read back.
  - The Desktop UI was also clicked through against the emulator by `MatchPanelUiTest.againstEmulator`: open the card, start it through the dialog, see the confirmation, post a score, and double-click while an update is in flight. It passed, and the match read back as LIVE with the posted score.
  - **Not done:** no one has used the app by hand with a real Google sign-in. Android was not run on a device for this ticket; its build and host tests pass, and the panel UI is shared code.
- [x] **Empty or over-long scores are blocked by the same shared rule the use case enforces.** Met.
  - `MatchPanel` uses `validateScoreUpdate` and `scoreFieldBlock`; `MatchUpdateStore.publishScore` uses `validateScoreUpdate`.
  - Covered by `ScoreRulesTest`, `MatchUpdateTest.invalidScoresAreBlockedByTheSharedRuleAndNothingIsSent`, and the UI checks in `MatchPanelUiTest` (field messages, **Post score** disabled, nothing sent).
  - The emulator test confirms the server draws the line in the same place: blank and 33 characters refused, 32 accepted.
- [x] **A double tap never sends two updates; a failure never looks like a success.** Met.
  - The `Mutex` in `MatchUpdateStore` makes the second call return `Ignored`, tested in `aDoubleTapSendsOneUpdate`. A real double click in the UI sends one request, against both the fake server and the emulator (`MatchPanelUiTest`).
  - The button and the confirmation dialog are disabled while sending.
  - Success comes only from `ConfirmedUpdate`, which is set only after a `{ matchId, status: "LIVE" }` answer (`anUnexpectedAnswerIsNeverShownAsSuccess`).
  - Failures keep the last confirmed score as stale (`aFailureKeepsTheLastConfirmedScoreAndMarksItStale`).
- [x] **The score-update use case is shared logic with tests and is reused by #21.** Partly met.
  - `MatchUpdateStore` and `MatchUpdateRepository` are in `sharedLogic` and tested.
  - Reuse by #21 can only be confirmed when #21 is built.
- **Platforms:** Android (debug APK builds, host tests pass) and Desktop (JVM and snapshot tests pass) were built and tested.
  - **iOS was not built or tested.** It needs macOS/Xcode.
  - `:sharedLogic:compileKotlinIosSimulatorArm64` already fails on `main`, with three `@Throws` errors in `AuthRepository.kt`, `FirebaseCallableClient.kt` and `FirebaseIdTokenProvider.kt`. This branch doesn't touch those files. The new public suspend APIs list `CancellationException` in `@Throws`.

## Deviations / decisions

- **"Server-confirmed score and time".** `publishMatchUpdate` answers only `{ matchId, status }`, and `getMatches` returns no `updatedAt`.
  - The confirmed score shown is the exact (trimmed) value the server accepted in its transaction.
  - The time is when this device received the confirmation, shown in IST.
  - A real server timestamp needs a backend change.
- **Scores are trimmed** before they are checked and sent. The server checks `trim().length > 0` but measures length untrimmed, so trimming keeps the two rules in agreement and avoids storing stray spaces.
- **Owner, Organiser and Scorer see the actions; Desk and Viewer get read-only text.** The server still decides: today it checks only the `organizer` claim (spec §4.1).
- **The start confirmation uses the Primary button, not Danger.** Starting is consequential but isn't a delete. The dialog text says it can't be undone.
- **The match is shown as LIVE right after a confirmed start, before the fixture list catches up** (`withConfirmed`). A fixture list loaded after the confirmation always wins.
- **Requests run in the fixture screen's scope**, and the sheet or pane can't be closed while one is in flight. Closing the panel never cancels an update the server may be applying, and its outcome is always seen.
- **`MatchUpdateRepository` is a separate interface** from `MatchRepository`, so the existing fixture fakes (tests and snapshots) didn't need to change.
- **The emulator check used the backend's merged `main`.** The local URJA Users checkout is on `ticket-98-live-clock-throttle`, so `origin/main` was exported to a temporary folder and run on other ports, leaving that checkout untouched.

## Open questions / follow-ups

- **Fix the existing iOS compile errors on `main`** (`@Throws` on `FirebaseIdTokenProvider.getIdToken`, `AuthRepository`, `FirebaseCallableClient.call`), then build and run on macOS/Xcode.
- **Clock/detail text and the `notify` flag** are waiting for URJA-App#98, which is still open; its branch already accepts both. When it merges:
  - add the hidden clock field to the score form;
  - decide on the push warning, since with #98 a live update pushes only when `notify` is true, and throttled.
- **Server timestamp:** if the PM wants the server's own update time rather than the device's, `publishMatchUpdate` (or `getAdminMatches`, URJA-App#97) should return `updatedAt`.
- **A by-hand pass on an Android phone** (How to test, step 3) is still worth doing. Desktop is covered by `MatchPanelUiTest`, and the panel is the same shared code on Android.
