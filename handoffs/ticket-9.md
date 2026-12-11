# Handoff — Ticket #9

**Ticket:** #9 — Match announcement (pick a match, review the server's copy, send)
**Branch:** `ticket-9-match-announcement`, rebased onto `main`. Its dependency, #6, is merged. **Backend URJA-App#108 (PR Khetan-Technologies-hub/URJA-App#147) is merged**; it provides the announcement callables.

## Summary

- On an upcoming or live match's panel, owners and organisers see **Announce match…**. It opens a dialog:
  1. The server builds the announcement (`previewMatchAnnouncement`: teams, stage, kickoff in IST, venue and location). The dialog shows it read-only, with "can't be edited here".
  2. **Send announcement**, then an explicit **Yes, send it now** ("pushes to every fan with match notifications on and can't be undone").
  3. The server's counts: "Sent by the server to N devices · M failed".
- The app saves the server's copy unchanged (`saveAnnouncement`, kind `MATCH`, audience all), then calls `sendAnnouncement`. No push is sent from the client, and no provider credentials are in the app.
- **A retry can't send twice:** the draft is saved once and its id reused. The server's idempotency key `announcement_{id}` means a re-send pushes nothing (shown as "Already sent earlier…").
- **A venue without a verified location** (`NO_VENUE_LOCATION`), or a match without a kickoff, shows a clear reason, and there's no Send button.

## Files changed

- `sharedLogic/.../announcements/MatchAnnouncement.kt` (new):
  - preview and result models, `AnnouncementError`;
  - the repository interface and its callable implementation;
  - `canAnnounce`, `AnnouncementState`, `MatchAnnouncementStore`.
- `sharedLogic/.../auth/AdminServices.kt`: `announcements`.
- `sharedLogic/.../i18n/Strings.kt`, `EnglishStrings.kt`: "Match announcement (#9)" strings.
- `shared/.../ui/matches/AnnouncementDialog.kt` (new).
- `shared/.../ui/matches/MatchPanel.kt`:
  - the **Announce match…** action and the dialog host;
  - `LocalMatchAnnouncements` and `LocalAdminPlatform`;
  - `Muted` and `matchTitle` are now internal.
- `shared/.../App.kt`: provides the repository and platform. A new `platform` parameter defaults to desktop or android.
- `shared/src/iosMain/.../MainViewController.kt`: `platform = "ios"`.
- Tests:
  - `sharedLogic/src/commonTest/.../announcements/MatchAnnouncementTest.kt` (new, 4 tests): unchanged copy, counts, a retry reusing the id, the no-location reason, the 404 mapping, roles.
  - `desktopApp/src/test/.../AnnouncementUiTest.kt` (new, 3 tests): preview → confirm → counts; a venue without location; scorers don't see it.
- `ARCHITECTURE.md`: "Match announcements (ticket #9)".

## How to test

`./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass (sharedLogic 87, desktop 15).

One full run failed and I didn't capture which task. The next full run, and two reruns of the desktop tests, passed. If CI flakes, look at the Compose UI tests first.

Not run against the emulator: the callables are in URJA-App#147, which isn't merged.

## Acceptance criteria

- [x] **The preview is built by the server from trusted match and venue data; the app cannot edit facts in it.** Met: the preview is read-only, and the saved copy is exactly the server's (tested).
- [x] **Sending requires an explicit confirmation; a retry cannot send twice.** Met: two-step send, the draft id is reused, and the server is idempotent.
- [x] **A match whose venue has no verified location cannot be announced, with a clear reason.** Met.

## Deviations / decisions (made without the Manager)

1. **Placement:** an action in the match panel rather than a new navigation section, which keeps within the five-sections rule. Completed matches can't be announced.
2. **Who can announce:** owners and organisers only, matching the server.
3. **Audience is everyone with match notifications on**: kind `MATCH` → the `matchStarting` category on the server. There's no audience picker here.
4. **The server's `sendAnnouncement` now returns `failed`.** I added it to URJA-App#147 for this ticket.
5. **Platform:** uses `main`'s `AdminPlatform` (iOS passes `AdminPlatform.IOS`).

## Review fixes (Manager review of PR #35)

1. **Rebased onto `main`**, using its `AdminPlatform` and `callAdmin`/`AdminCallException` instead of a string platform and a separate error mapping. The CompositionLocals are gone.
2. **Reopening can't send twice.** `MatchAnnouncementStore` is now one per session (built in `AuthGate`) and keeps each match's draft id until the server confirms the send. Closing and reopening the dialog reuses it; a changed copy updates the same draft; if the server says it already went out (`SENT`), sending again only returns the earlier counts. Checked against URJA-App `main` on the emulators: updating a sent draft is refused with `SENT`, and a re-send returns `alreadySent: true`.
3. **A repeat is never by accident:** a match announced this session shows "You announced this match at …".
4. Tests: `MatchAnnouncementTest` 7 (3 new: reopen after a failed send, a changed copy, the repeat note); `AnnouncementUiTest` 3. The scorer case now gives the scorer the match's sport (since #20 scorers only see their sports).

Limits: the kept ids live for the session only. The server doesn't rebuild a `MATCH` announcement's copy on save, so only this app keeps it unchanged (backend follow-up).

## Open questions

- Should general (non-match) announcements get their own screen? That's a separate ticket in spec §6.8.
- iOS: not built (no Mac).
