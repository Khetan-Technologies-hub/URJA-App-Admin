# Handoff — Ticket #13

**Ticket:** #13 — [Check-in] Configure check-in sites per sport
**Branch:** `ticket-13-checkin-sites`, rebased onto `main` (the #27–#33 chain is merged). **Backend URJA-App#103 (PR Khetan-Technologies-hub/URJA-App#148) is merged.**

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
  - `sharedLogic/src/commonTest/.../checkin/CheckInSitesTest.kt` (new, 4 tests): the range rule at every boundary, venue helpers including the multi-venue case, and the store (blocked, saved, refused).
  - `desktopApp/src/test/.../CheckInSitesUiTest.kt` (new, 2 tests): copy a venue, an out-of-range radius blocks Save, fix it, save, see the server's confirmation, which hides while edited; and a failed second save keeps the typed values, drops the old confirmation and shows its error only on its sport; Refresh sites clears it.
- `ARCHITECTURE.md`: "Check-in sites (ticket #13)".

## How to test

`./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass.

## Acceptance criteria

- [x] **Values outside the #85 ranges are blocked by a shared rule.** Met.
- [x] **Saved settings make `getVenueCheckIn` stop returning `NOT_OPEN` for that sport's live matches (emulator).** Checked on the backend: URJA-App `functions/test/checkinSites.test.ts` passes on the Firestore and Auth emulators (4/4), including "valid settings from an organiser open check-in for the sport's live match" (`NOT_OPEN` → `AVAILABLE`). The app sends exactly that call and reads the same answer fields. The app itself was **not** run against the emulators.

## Review fixes (Manager review of PR #36)

1. **A failed save no longer looks saved:** the card drops typed values only when `save` returns `Saved`, and a new attempt clears the last "Server confirmed" notice.
2. **Errors stay on their sport:** the store records `saveErrorSportId`; other cards don't show it.
3. **Rotation:** unsaved values per sport survive rotation and process death.
4. **Defaults in shared logic:** `SiteDraft.NEW` / `CheckInRanges.DEFAULT_RADIUS`, `DEFAULT_MIN_STAY`.
5. The form validates with the session's real role; the unreachable `Blocked(emptyList())` is gone.

## Phone test fixes (Galaxy A15, local emulators)

Tested on an Android phone against the local emulators: range rule, copy-from-venue, save, `getVenueCheckIn` `NOT_OPEN` → `AVAILABLE`, a failed save, process death, location denied and Maps all worked. Three wording and display fixes followed:

1. The page banner is its own intro ("Each sport has one check-in site…"), not the stay field's helper.
2. A save error now has a **Refresh sites** button, which the error's "Refresh to check" asks for. A successful refresh clears the error.
3. "Server confirmed" shows only while the form still holds the saved values; editing hides it.

## Precise location (Manager, after the phone test)

The point must be precise. **Use my current location** (venues and check-in sites) now follows one shared rule, `pointFromLocation` in `sharedLogic/location`:

- only a fix accurate to **±50 m or better** (`LocationPrecision.MAX_ACCURACY_METERS`) fills the point, and the note states the accuracy; a rougher fix fills nothing and says why;
- Android asks for **precise** permission; approximate-only is reported (`LocationResult.ApproximateOnly`) instead of filling a point kilometres off. It listens to **GPS, network and fused together** for up to 20 s, stops at the first fix within ±20 m (`TARGET_ACCURACY_METERS`), otherwise keeps the best. (On the Galaxy A15 the platform fused provider is low-power and reports ±100 m, so trusting it first was wrong.)
- Phone check, indoors: GPS gave no fix in 20 s and network/fused gave ±100 m, so the app refused the fix and said why, as intended. A live precise fix still needs a test outdoors or near a window;
- iOS with reduced accuracy gives a fix kilometres wide, which the same ±50 m rule refuses;
- coordinates keep **7 decimal places** (about 1 cm), so 30.3559445, 76.3713872 is stored and shown exactly (checked on the phone).

## Deviations / decisions (made without the Manager)

1. **No map picker or in-app map**, the same decision as #12, so no map SDK or key. "Open the point in Maps" plus the stated radius stand in for it.
2. **A site is per sport** (#85). When a sport uses more than one venue, the page warns instead of offering several sites.
3. **Copy-from-venue** offers the sport's own venues first, otherwise the first four venues with coordinates.
4. **New sites default to 150 m / 20 min** in the form. Nothing is saved until Save.

## Open questions

- Is a real map (with a radius circle) needed? It would need a map SDK and key.
- iOS: not built (no Mac).
