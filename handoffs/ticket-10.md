# Handoff — Ticket #10

**Ticket:** #10 — [Points] Show the points leader and leaderboards
**Branch:** `ticket-10-leaderboards`, rebased onto `main` (`7c56427`). Its dependency, #5, is merged. Backend URJA-App#101 (PR Khetan-Technologies-hub/URJA-App#144) is **merged** on URJA Users `main`; nothing is deployed.

## Summary

- The **Leaderboard** section, which was a placeholder, now:
  - calls `getLeaderboards`;
  - shows the **current leader** (display name, college, "Leaderboard points: N"), or **Joint leaders** when several athletes tie at the top;
  - shows the **top 10 athletes** and **top 10 colleges** in the server's rank order.
- A note says the ranking is by leaderboard points and that wallet balances aren't shown or used.
- **Refresh** on demand. A failed refresh keeps the last boards with the stale banner. A first-load failure shows the error, worded for a load, with Retry. A server without the callable says leaderboards "aren't available yet".

## Files changed

- `sharedLogic/.../leaderboard/Leaderboards.kt` (new): models, `parseLeaderboards` (reads `totalPoints` only), `Leaderboards.leaders`, `leaderboardErrorKey`, `CallableLeaderboardRepository` (through `callAdmin`), `LeaderboardStore`, `LEADERBOARD_TOP_N = 10`.
- `sharedLogic/.../auth/AdminServices.kt`: `leaderboards`.
- `sharedLogic/.../i18n/Strings.kt`, `EnglishStrings.kt`: "Leaderboards (#10)" strings.
- `shared/.../ui/leaderboard/LeaderboardScreen.kt` (new).
- `shared/.../ui/auth/AuthGate.kt`: builds one `LeaderboardStore` per session for the roles that see the section. `ui/shell/AppShell.kt`, `App.kt`: wiring.
- Tests:
  - `sharedLogic/src/commonTest/.../leaderboard/LeaderboardsTest.kt` (new, 5 tests): only `totalPoints` is read (a wallet field is ignored), the server's rank order, malformed answers rejected, tied leaders, no college ids as names, the emulator's real answer, stale on failure, load wording and "not available";
  - `desktopApp/src/test/.../LeaderboardUiTest.kt` (new, 3 tests): the leader and both boards; tied leaders with the same name (this crashed before); an empty board says so once.
- `ARCHITECTURE.md`: "Leaderboard (ticket #10)".

## How to test

`./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass.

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

## Review fixes (PR #37 review)

- **Crash on ties fixed.** The server gives tied athletes the same rank, and "Athlete" is its default name, so rows keyed by rank and name clashed and Compose threw. Rows are now keyed by position.
- **Tied leaders all shown** as **Joint leaders**; none is picked over the others.
- **Main's call helpers:** `callAdmin` and `AdminCallError`, with the load wording from #45. The leaderboard's own offline, permission and unknown strings are gone. A server without the callable (HTTP 404) still says leaderboards aren't available yet.
- **One store per session**, built in `AuthGate`, so switching sections keeps the boards.
- **No college ids as names:** an athlete row without a college name shows none. An empty board says "no grades yet" once, and an empty college board says so.

**Checked on the emulators** (separate ports, URJA Users `main` `5f5151a`):
- seeded four `pointsAccounts` (two "Athlete"s tied on 100, one with no college name; Ravi on 50; one ungraded), rebuilt the boards with the server's own `rebuildLeaderboards`, and called `getLeaderboards` as a signed-in user;
- it returned ranks 1, 1, 3, no wallet field, and the ungraded account left out. That answer is now a test.

**Backend follow-up (not fixed here):** a college's name on the college board can come back as its id (`"college":"col_pec"`). `rebuildLeaderboards` takes the name from the first member it sees, and that member may have no college name. The app can't tell an id from a name there.

**Not tested:** the app itself against the emulators (only the callable's answer was), iOS (no Mac), and Android on a device.
