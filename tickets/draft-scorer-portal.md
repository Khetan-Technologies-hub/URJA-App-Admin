# [Matches] Scorer portal: live scoreboard with the sport's score buttons

Part of #1 · Replaces the keypad presets in #7

## Summary
A scorer, usually on the laptop at the ground that the camera is connected to, opens their match and updates the scoreboard by tapping the score buttons the admin set up for that sport. Each tap is sent to the server, and the board shows the server-confirmed score.

Spec: `docs/specification.md` §5.9, §5.10, §6.3, §6.10.

## Scope
- **Home:** today's matches for the scorer's assigned sports only, LIVE first.
- **Scoreboard screen, built from the sport's scoring definition:**
  - both teams, their counters and the formatted score
  - per team, the admin-defined buttons, large enough for touch
  - Desktop: each button's shortcut key, e.g. `4` and `6` for team A, with Shift for team B
  - **Undo last** sends a correcting update
  - Start match (UPCOMING → LIVE) as in #7, with its confirmation
- **Sending scores:**
  - Each tap applies the shared scoring engine and calls `publishMatchUpdate({ matchId, status: "LIVE", scoreA, scoreB })`.
  - While a request is in flight, further taps queue in order, are shown as pending, and never send twice.
  - After a failure, the last confirmed score stays visible, labelled stale, with Retry.
- **Last confirmed:** show the server-confirmed score and the time of the last successful update, clearly apart from pending taps.
- **Push warning:** every score update currently pushes to all users, until throttling ships, and the screen says so.
- **Finalise:** goes to #8.
- **Streaming is out of scope.** The stream runs from the laptop separately (see the streaming open question). This screen leaves room for a stream status indicator later.

## Acceptance criteria
- [ ] A scorer sees and can score only matches of their assigned sports.
- [ ] Buttons match the sport's saved definition; changing the definition (between matches) changes the board.
- [ ] Each tap results in exactly one server update; a double tap or retry never double-counts; a failure never looks like a success.
- [ ] Undo and queued taps are shared logic with tests.
- [ ] Desktop shortcuts work; touch targets are at least 48 dp on Android and iOS.
- [ ] Works on Android, iOS and Desktop against the emulator.

## Architecture
- Follow `ARCHITECTURE.md` and KMP Architecture v2. Scoring engine, queue and blocking reasons in `sharedLogic`; screens and UI state in `shared`.
- Design the scoreboard with `ui-ux-pro-max` using the design-system tokens and components.
- Callables only through the shared Ktor client; no direct Firestore writes; never show a success the server did not confirm.

## Depends on
#4, #5, #6, the "Set up sports and their scoring buttons" ticket and the "Assign a sport to scorer emails" ticket. Backend: as listed in those tickets, plus update throttling for pushes.

## Platforms
Android, iOS and Desktop (Desktop is the main device at the ground).
