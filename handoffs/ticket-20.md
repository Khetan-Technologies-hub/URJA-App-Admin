# Handoff — Ticket #20

**Ticket:** #20 — [Admin] Assign a sport to scorer emails
**Branch:** `ticket-20-assign-scorers`, based on `main` (#27, #28 and #29 are merged).
**Backend:** Khetan-Technologies-hub/URJA-App#141 (ticket URJA-App#114), **merged 9 Dec 2026**: `assignSportScorer` (owner only), `listScorers`, `getMyAdminProfile`, the `sportIds` claim, pending assignments, and the `publishMatchUpdate` sport check. `getAdminMatches` (URJA-App#97) is merged too.

## Summary

- **Content → Scorers** lists every sport with its scorer emails, and pending emails marked "Pending · hasn't signed in yet".
  - **Owners** add an email to a sport (Assign) and remove one (behind a confirmation).
  - **Organisers** see the list read-only, as `assignSportScorer` is owner-only on the server.
  - Each change shows only after the server confirms: "… now scores Cricket", "… will score Cricket after their first sign-in", or "… no longer scores Cricket".
  - A notice says a new sport applies at the scorer's next sign-in (or within an hour), and removing one signs them out at once. That's the backend's rule: it revokes refresh tokens only when access is lost.
- **Scorers see only their sports.** The ID token's `sportIds` claim becomes `UserSession.assignedSportIds`. The shared `sportsScorableBy(session)` rule drives `visibleTo`, which now filters fixtures by `sportId` instead of the dropped per-match `scorerUids`.
- **Server refusals have their own messages:** "You aren't assigned to score this sport…" (`SPORT_NOT_ASSIGNED`) and "This match has no sport set…" (`NO_SPORT`).

## Files changed

**Shared logic**
- `auth/AdminClaims.kt`: `sportIds` from the token, passed to the session.
- `model/UserSession.kt`: `assignedSportIds`.
- `model/AdminMatch.kt`, `matches/AdminMatchMapper.kt`: `sportId` replaces `scorerUids`.
- `matches/FixtureFilter.kt`: `visibleTo(matches, session)` and `sportsScorableBy(session)`.
- `matches/MatchUpdateError.kt`: `SPORT_NOT_ASSIGNED` and `NO_SPORT`, from `details.reason`.
- `scorers/ScorersStore.kt` (new):
  - `Scorer`, `ScorerChange`, `ScorersRepository`, `CallableScorersRepository` (an answer that doesn't reflect the request isn't success);
  - `AssignBlockReason` / `validateAssignment` (owner only, valid email);
  - `scorersOf`;
  - `ScorersState`, `AssignOutcome`, `ScorersStore`.
- `navigation/Section.kt`: `ContentPage.SCORERS`. `auth/AdminServices.kt`: `scorers`. `i18n/*`: 23 keys.

**Shared UI**
- `ui/content/ScorersScreen.kt` (new): per-sport cards with emails, pending state, Assign and Remove (owner), the outcome line, and stale/loading/error states.
- `ui/content/ContentScreen.kt`, `ui/shell/AppShell.kt`, `ui/auth/AuthGate.kt`, `App.kt`: wire `ScorersStore`.
- `ui/matches/MatchesScreen.kt`: `visibleTo(state.matches, session)`.

**Tests**
- `sharedLogic/.../scorers/ScorersTest.kt` (6 tests):
  - the `sportIds` claim reaches the session;
  - scorer refusals map to their reasons;
  - only owners assign, and emails are checked;
  - the request body (sport, normalised email, assign, platform) and the reload;
  - `scorersOf` groups by sport, pending included;
  - a mismatched answer isn't success;
  - a non-owner is blocked without a call.
- `matches/FixtureFilterTest.kt`: per-sport visibility (owner, organiser and viewer see all; a scorer sees only their sports, never a fixture without `sportId`), and `sportsScorableBy` per role.
- `matches/AdminMatchMapperTest.kt`: reads `sportId` and `published`.
- `auth/AuthRepositoryTest.kt`: a pending scorer gets in on first sign-in; a failed or negative check stays access-denied (not signed out); an account with a role never asks.
- `desktopApp/.../ScorersScreenUiTest.kt`: an owner assigns a never-signed-in email (pending shown), then removes it through the dialog.

**Docs:** `ARCHITECTURE.md` "Scorers per sport (ticket #20)".

## How to test

1. `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass.
2. Manual, with URJA Users `main` and the emulators running:
   - As the owner, Content → Scorers → Cricket → assign a never-signed-in email: "Pending".
   - Sign in as that scorer: straight in (no access-denied), and the Matches list shows only cricket fixtures.
   - Start a football match as that scorer: "You aren't assigned to score this sport…".
   - Check the audit log (Content → Roles → Audit log): `assignSportScorer` entries.

## Acceptance criteria

- [ ] **Assigning and removing works against the emulator; access changes after the next token refresh.** Not run against the emulator yet (#141 is merged, so it can be). The backend's own emulator tests cover assign/remove/claims, and the app flow is covered with a fake server (unit and UI tests).
- [x] **A scorer can't update another sport's match (the server refuses; the app shows the reason).** Met: the server check is in #141, and the app maps `SPORT_NOT_ASSIGNED` / `NO_SPORT` to their own messages (tested).
- [x] **The visibility rule is in `sharedLogic` and unit-tested.** Met (`sportsScorableBy`, `visibleTo`).
- [x] **Every assignment change appears in the audit log.** Met by the server (#141), shown in #18's audit log.
- [ ] **Works on Android, iOS and Desktop.** Android builds and Desktop is tested; **iOS is not built** (no Mac).

## Deviations / decisions (made without the Manager)

1. **Owner-only assignment**, matching the backend I wrote for #114 (the PO question is open). Organisers see the list read-only.
2. **Scorers never see a fixture without `sportId`** (review fix): the server refuses their updates to it (`NO_SPORT`), so an organiser must set the sport first.
3. **`sportIds` is read only from the token**, not also from `adminUsers/{uid}`. The token is what the server checks.
4. Scorers are managed on their own Content page rather than inside each sport's form; it lists all sports at once.

## Review fixes (Gate 2)

- **Fixtures load from `getAdminMatches`** (URJA-App#97 is merged), which returns `sportId`, so scorers really see only their sports. Drafts it returns are labelled "Draft".
- **Only scorers are filtered.** Viewers open Matches too and score nothing; filtering by "sports you may score" would have emptied their list.
- **Pending scorers get in on first sign-in:** with no role in the token, the app calls `getMyAdminProfile` (which applies the pending assignment) and refreshes the token (`PendingAccessCheck`). "Check again" does the same.
- **The sign-out notice matches the backend:** a new sport applies at the next sign-in or within an hour; removing one signs the scorer out.
- **A failed assign keeps the typed email**; it clears only after the server confirms.
- **Who assigned:** each scorer shows "Assigned {date} by {you or the owner's email}" (owners see emails from the roles list); pending ones show when they were assigned.
- Merged `main` (#27, #28, #29) and resolved the i18n conflicts by keeping both sides' keys.

## Open questions

- PO: may organisers assign scorers?
- Organisers can't name who assigned a scorer (only owners have the admin list); the backend could return the assigner's email in `listScorers`.
- iOS: not built or run (no Mac).
