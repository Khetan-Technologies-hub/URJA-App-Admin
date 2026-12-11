# Handoff — Ticket #10

**Ticket:** #10 — [Points] Show the points leader and leaderboards
**Branch:** `ticket-10-leaderboards`, from `main`. Its dependency, #5, is merged. **Needs backend URJA-App#101 (PR Khetan-Technologies-hub/URJA-App#144, open)** for `getLeaderboards`.

## Summary

- The **Leaderboard** section, which was a placeholder, now:
  - calls `getLeaderboards`;
  - shows the **current leader** (display name, college, "Leaderboard points: N");
  - shows the **top 10 athletes** and **top 10 colleges** in the server's rank order.
- A note says the ranking is by leaderboard points and that wallet balances aren't shown or used.
- **Refresh** on demand. A failed refresh keeps the last boards with the stale banner. A first-load failure shows the error with Retry. A server without the callable says leaderboards "aren't available yet".

## Files changed

- `sharedLogic/.../leaderboard/Leaderboards.kt` (new): models, `parseLeaderboards` (reads `totalPoints` only), `LeaderboardError`, `CallableLeaderboardRepository`, `LeaderboardStore`, `LEADERBOARD_TOP_N = 10`.
- `sharedLogic/.../auth/AdminServices.kt`: `leaderboards`.
- `sharedLogic/.../i18n/Strings.kt`, `EnglishStrings.kt`: "Leaderboards (#10)" strings.
- `shared/.../ui/leaderboard/LeaderboardScreen.kt` (new).
- `shared/.../ui/shell/AppShell.kt`, `ui/auth/AuthGate.kt`, `App.kt`: wiring.
- Tests:
  - `sharedLogic/src/commonTest/.../leaderboard/LeaderboardsTest.kt` (new, 2 tests): only `totalPoints` is read (a wallet field is ignored), the server's rank order, malformed answers rejected, and stale on failure;
  - `desktopApp/src/test/.../LeaderboardUiTest.kt` (new): the leader and both boards render.
- `ARCHITECTURE.md`: "Leaderboard (ticket #10)".

## How to test

`./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass (sharedLogic 85, desktop 13).

## Acceptance criteria

- [x] **Values come only from the server response.** Met.
- [x] **Wallet balance is never shown or used for ranking.** Met: only `totalPoints` is parsed (tested with a wallet field present).

## Deviations / decisions (made without the Manager)

1. **Top N is 10** for both boards.
2. **Section access is unchanged:** owner, organiser and viewer see it, as `visibleSections` already says.
3. **"Leaderboard points"** follow the #101 default (prediction points). If the PO changes the basis (spec §11 Q5), only the server changes.

## Open questions

- Should Admin show more than the top 10, or let you search an athlete?
- iOS: not built (no Mac).
