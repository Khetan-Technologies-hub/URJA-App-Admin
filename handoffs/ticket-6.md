# Handoff — Ticket #6

**Ticket:** #6 — [Matches] Show fixtures from the server grouped by day and status
**Branch:** `ticket-6-fixtures-list` (base `main`)

## Summary

The Matches section now shows the real fixture list from the server instead of a placeholder.
`CallableMatchRepository` calls `getMatches` through the shared `FirebaseCallableClient` and maps
the result into a new shared `AdminMatch` model, which has a default for every field. Failures
become a typed `MatchLoadError` with one English message each.

The engine that groups, sorts, searches and filters lives in `sharedLogic` and is unit-tested:
- fixtures are grouped by day;
- within a day, LIVE comes first, then upcoming, then completed, each in kickoff order;
- search matches team names, short names or sport;
- the sport filter narrows the list.

Times are always shown in IST: from `kickoffAt` when the response has it, otherwise from the
server's `startTimeLabel`.

`FixturesStore` holds one list per signed-in user. A failed refresh keeps the last
server-confirmed list and marks it stale with its update time.

The shared `MatchesScreen` was designed with `ui-ux-pro-max` and uses the existing design system:
- search and sport filter chips;
- a refresh button, plus pull-to-refresh on phones and tablets;
- day headings with match counts and fixture cards, in a grid that adds columns on wide windows;
- a stale banner pinned above the list.

## Files changed

**Shared logic — `sharedLogic/src/commonMain/.../`**
- `model/AdminMatch.kt` (new): `AdminMatch` and `AdminBonusQuestion`, with a default for every field. `kickoffAtMillis` and `scorerUids` are nullable until the server returns them.
- `model/MatchStatus.kt`: `fromWire()` maps the server status; unknown values read as UPCOMING.
- `matches/AdminMatchMapper.kt` (new): `parseMatches` reads `{ matches: [...] }`.
  - Missing or mistyped fields take their defaults.
  - Entries without an `id` are skipped.
  - It returns `null` when there is no `matches` array.
- `matches/MatchLoadError.kt` (new): typed load reasons (`NOT_SIGNED_IN`, `NO_PERMISSION`, `OFFLINE`, `DATA_PROBLEM`, `NOT_CONFIGURED`, `UNKNOWN`), mapped from callable statuses, plus `MatchLoadException`.
- `matches/MatchRepository.kt` (new): the `MatchRepository` interface and `CallableMatchRepository`, which calls `getMatches` and reports `NOT_CONFIGURED` when the build has no Firebase settings.
- `matches/FixtureFilter.kt` (new): `FixtureQuery`, `FixtureDay`, `groupFixtures`, `matchesQuery`, `fixtureSports`, `visibleTo` and `kickoffTimeLabel`.
  - Days are sorted ascending, with unscheduled days last.
  - Within a day: LIVE, then UPCOMING, then COMPLETED, then by kickoff time, then by ID.
  - A scorer sees only matches listing them in `scorerUids`, once that field exists.
- `matches/IstTime.kt` (new): formats epoch time as `hh:mm AM IST` and reads the server's time labels for sorting.
- `matches/FixturesStore.kt` (new): `FixturesState` and `FixturesStore`.
  - It loads the list and stamps it with the time it was last updated.
  - A failed refresh keeps the list and sets the error.
  - A refresh started while another is running is dropped.
- `auth/AdminServices.kt`: adds `matches: MatchRepository`, built from the shared callable client.
- `i18n/Strings.kt`, `i18n/EnglishStrings.kt`: 21 `fixtures_*` keys and their English text.

**Shared UI — `shared/src/commonMain/.../`**
- `ui/matches/MatchesScreen.kt` (new): the fixture screen.
  - Toolbar, sport chips, pinned stale notice, and pull-to-refresh on touch devices only.
  - Loading, failed-first-load, empty and no-results states.
  - Day headings and fixture cards.
- `ui/shell/AppShell.kt`: takes `fixtures: FixturesStore?`. The Matches section shows `MatchesScreen` when a store is passed, and the placeholder otherwise (previews, snapshots).
- `ui/auth/AuthGate.kt`: creates one `FixturesStore` per signed-in user, inside the existing per-user `key`, and passes it to the shell.
- `App.kt`: passes `services.matches` into `AuthGate`.
- `ui/theme/UrjaDimens.kt`: adds the `fixtureCardMinWidth` token (320 dp).

**Tests**
- `sharedLogic/src/commonTest/.../matches/AdminMatchMapperTest.kt` (new, 5 tests): a full server match, defaults for missing or mistyped fields, entries skipped without an ID, `scorerUids`, and the missing array.
- `.../FixtureFilterTest.kt` (new, 10 tests): day grouping and labels, status/time order, `kickoffAt` versus label, search, sport plus search, sport list, scorer visibility before and after `scorerUids`, and IST labels.
- `.../IstTimeTest.kt` (new, 2 tests): IST formatting across midnight and noon, and parsing labels.
- `.../FixturesLoadingTest.kt` (new, 7 tests): against a Ktor `MockEngine`.
  - Load from the server, and keep the list stale after a failed refresh.
  - A later success clears the stale mark.
  - Callable errors map to typed reasons, including no token → not signed in.
  - Unconfigured build, and an overlapping refresh being ignored.
- `desktopApp/src/test/.../LayoutSnapshotTest.kt`: `fixtureList()` renders 7 snapshots: phone, phone at 2× font, phone stale, Desktop wide, Desktop medium stale, Desktop error, Desktop empty.

**Docs**
- `ARCHITECTURE.md`: a "Fixtures (ticket #6)" section. "Not built yet" now names match *actions* instead of match operations.
- `docs/design-system.md`: a "Fixture list (ticket #6)" section covering the toolbar, grid, card, states and refresh rules.

## How to test

1. Unit tests, layout snapshots and the Android build:
   ```
   ./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug
   ```
   Snapshots are written to `desktopApp/build/layout-snapshots/fixtures-*.png`.
2. Against the Functions emulator, from the URJA Users repo:
   ```
   npm --prefix functions run build
   firebase emulators:start --only auth,firestore,functions --project demo-urja-admin
   FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 GCLOUD_PROJECT=demo-urja-admin node functions/scripts/seed-matches.mjs
   ```
3. In this repo's `local.properties`, set the emulator values below (see `local.properties.example`), and put the real ones back afterwards.
   - `urja.firebase.projectId=demo-urja-admin`
   - `urja.firebase.region=us-central1`
   - `urja.authEmulatorUrl` and `urja.functionsEmulatorUrl` = `http://127.0.0.1:9099` and `http://127.0.0.1:5001`
   - `urja.android.authEmulatorUrl` and `urja.android.functionsEmulatorUrl`: the same URLs on a USB device with `adb reverse tcp:9099 tcp:9099` and `adb reverse tcp:5001 tcp:5001`, or `10.0.2.2` on the Android emulator.
4. Run the app (`./gradlew :androidApp:installDebug` or `:desktopApp:run`) and sign in with Google. You'll see "No admin access" at first. Then:
   - grant the role with `FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099 node functions/scripts/bootstrap-owner.mjs <email> --project demo-urja-admin`;
   - press **Check again**.
5. Check the Matches tab:
   - Five sample fixtures over three days, with LIVE first on Day 1 and times in IST.
   - The sport chips filter the list.
   - Search ("college b") narrows it.
   - Refresh or pull to refresh moves "Updated …" on.
6. Stale and error states:
   - Cut the route to Functions: `adb reverse --remove tcp:5001`, or stop the emulator. Scroll down and refresh. The list stays, and "Showing the last confirmed data from …" stays pinned under the toolbar.
   - Launch with no route: you'll get "Couldn't reach the server…" with Retry.
   - Add a malformed `matches/*` document to the emulator and refresh: "A fixture on the server has invalid data…" appears while the list is kept. Delete the document and refresh to recover.

## Acceptance criteria

- [ ] **Fixtures load on all three platforms against the Functions emulator with seeded `matches`.** **Met on Android and Desktop; iOS not tested** (needs macOS and Xcode).
  - Android: checked on a Samsung SM-A156E phone and a Lenovo TB336ZU tablet against the Firestore and Functions emulators with the `seed-matches.mjs` fixtures. The phone shows one column, the tablet two.
  - Desktop: the app loaded the same fixtures in the wide sidebar layout.
  - The iOS shell needs no change, since the screen and logic are shared, but it was not built or run.
- [x] **A failed or offline refresh never blanks the list and shows a stale label.** Met.
  - Unit tests: `FixturesLoadingTest.failedRefreshKeepsTheLastListAndMarksItStale` and `aLaterSuccessClearsTheStaleMark`.
  - On the phone: an offline refresh while scrolled kept the list with the stale banner pinned on screen.
  - On the tablet: a malformed server fixture kept the list with stale plus data-problem banners, and recovered after the fixture was removed.
- [x] **Grouping, sorting and filtering are shared and unit-tested.** Met: everything in `sharedLogic/matches/FixtureFilter.kt`, with 10 tests in `FixtureFilterTest`.
- [x] **Unauthenticated or unauthorised errors show the right message.** Met.
  - Statuses map in `MatchLoadError.from`: `UNAUTHENTICATED`/401 → "Your session has ended…", `PERMISSION_DENIED`/403 → "This account isn't allowed to view fixtures…".
  - Tested in `FixturesLoadingTest.serverErrorsMapToTypedReasons` and `noTokenMeansNotSignedIn`.
  - On devices, only the offline and data-problem messages were seen live. The unauthenticated and unauthorised messages are covered by unit tests only.

## Deviations / decisions

- **`kickoffAt` is used when present.** The ticket says to keep the label strings until `getAdminMatches` exists. The URJA Users `ticket-93` branch (not yet on its `main`) already returns `kickoffAt` from `getMatches`, so the mapper reads it when present and formats it in IST, and falls back to `startTimeLabel` otherwise. The device check ran against that branch's Functions.
- **Scorer filtering is in place but inactive.** `visibleTo` limits a scorer to matches listing them in `scorerUids`. It treats a missing field as "show", so all matches show until URJA-App#97 adds the field, as the ticket asks.
- **The stale notice is pinned, not part of the list.** The first version put it at the top of the scrolling list. On the phone it scrolled out of sight after an offline refresh, so it now sits under the toolbar.
- **One banner for plain offline.** When the reason is just offline, only the stale banner shows. Reasons that need action (signed out, no permission, bad server data) add an error banner with their message.
- **Pull-to-refresh is touch-only.** Desktop uses the refresh button, following the `ui-ux-pro-max` guidance to avoid accidental refreshes. Touch devices get both.
- **A malformed server fixture has its own message (`DATA_PROBLEM`).** One malformed document makes `getMatches` fail the whole list with `data-loss` (spec §5.9), so a generic error would hide what organisers need to fix.
- **A not-signed-in error shows a message only.** It does not sign the user out automatically; the message tells them to sign out and back in.

## Open questions / follow-ups

- **iOS:** build and run on macOS and Xcode before release. The screen and logic are shared, and nothing iOS-specific changed.
- **Switch to `getAdminMatches`** (drafts, `kickoffAt`, `scorerUids`) when URJA-App#97 lands. Only the function name in `CallableMatchRepository` should change, since the mapper already reads those fields.
- **Should a "Your session has ended" load error sign the user out** and return them to the sign-in screen, instead of only showing the message? This is a PO/UX call.
- **Desktop keyboard shortcut for refresh** (for example F5 or Ctrl+R): spec §6.10 asks for keyboard support. The refresh button is focusable but has no shortcut yet.
- **Not checked live:** the offline/stale state on Desktop (the same shared code passed on both Android devices), and the unauthenticated and unauthorised messages on a device.
