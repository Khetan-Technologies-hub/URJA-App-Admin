# Handoff — Ticket #13

**Ticket:** #13 — [Check-in] Configure check-in sites per sport
**Branch:** `ticket-13-checkin-sites`, **stacked on `ticket-11-fixtures`**. That's the tip of the open chain #27 → … → #33, which contains its dependency #12 (PR #28). **Needs backend URJA-App#103 (PR Khetan-Technologies-hub/URJA-App#148)** for `upsertCheckInSite`/`listCheckInSites`.

## Summary

- **Content → Check-in sites** (owners and organisers). Each sport shows:
  - its current site ("Not set: check-in is closed", or "Check-in opens within R m of lat, lng after a stay of N min"), or a sample warning;
  - a warning when its events use more than one venue (one site covers one place).
- The editor has:
  - latitude and longitude, typed, **Copy from {venue}** (from the catalogue's venue coordinates), or **Use my current location** on Android and iOS;
  - radius (25–2000 m) and minimum stay (0–480 min), noting that stay changes affect new check-ins only;
  - **Open the point in Maps**;
  - **Save site**.
- The shared rule `validateSite` blocks values outside the #85 ranges, both in the form and in the store. A save shows only after the server confirms ("Server confirmed at hh:mm").

## Files changed

- `sharedLogic/.../checkin/CheckInSites.kt` (new):
  - models, `CheckInRanges`, `SiteBlockReason`, `validateSite`, `SiteDraft`;
  - venue helpers and `mapLink`;
  - the repository and its callable implementation;
  - `CheckInSitesStore`.
- `sharedLogic/.../navigation/Section.kt`: `ContentPage.CHECK_IN_SITES`.
- `sharedLogic/.../auth/AdminServices.kt`: `checkInSites`.
- `sharedLogic/.../i18n/Strings.kt`, `EnglishStrings.kt`: "Check-in sites (#13)" strings.
- `shared/.../ui/content/CheckInSitesScreen.kt` (new).
- `shared/.../ui/content/ContentScreen.kt`, `ui/shell/AppShell.kt`, `ui/auth/AuthGate.kt`, `App.kt`: wiring.
- Tests:
  - `sharedLogic/src/commonTest/.../checkin/CheckInSitesTest.kt` (new, 3 tests): the range rule at every boundary, venue helpers including the multi-venue case, and the store (blocked, saved, refused).
  - `desktopApp/src/test/.../CheckInSitesUiTest.kt` (new): copy a venue, an out-of-range radius blocks Save, fix it, save, see the server's confirmation.
- `ARCHITECTURE.md`: "Check-in sites (ticket #13)".

## How to test

`./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass (sharedLogic 147, desktop 20).

## Acceptance criteria

- [x] **Values outside the #85 ranges are blocked by a shared rule.** Met.
- [ ] **Saved settings make `getVenueCheckIn` stop returning `NOT_OPEN` for that sport's live matches (emulator).** Met on the backend side, not run from this app.
  - URJA-App#148's tests show an `upsertCheckInSite` save turns `getVenueCheckIn` from `NOT_OPEN` into `AVAILABLE`.
  - The app sends exactly that call (unit and UI tests). The app-against-emulator run wasn't done, because #148 isn't merged.

## Deviations / decisions (made without the Manager)

1. **No map picker or in-app map**, the same decision as #12, so no map SDK or key. "Open the point in Maps" plus the stated radius stand in for it.
2. **A site is per sport** (#85). When a sport uses more than one venue, the page warns instead of offering several sites.
3. **Copy-from-venue** offers the sport's own venues first, otherwise the first four venues with coordinates.
4. **New sites default to 150 m / 20 min** in the form. Nothing is saved until Save.
5. **Stacked** on the chain tip, not on `ticket-12-catalogue` directly, to avoid conflicts in `ContentPage`, `ContentScreen` and `AppShell`, which later PRs in the chain also change.

## Open questions

- Is a real map (with a radius circle) needed? It would need a map SDK and key.
- iOS: not built (no Mac).
