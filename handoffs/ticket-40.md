# Handoff — Ticket #40

**Ticket:** #40 — [Admin] Owner makes sports coordinators
**Branch:** `ticket-40-sports-coordinators`, seven commits over `main`: `a84514e`, `6c932f3`, `f59a3ca`, `c2ffb97` (handoff), the review fixes below, and this handoff update. Backend: URJA-App PR #158 (ticket URJA-App#156).

## Summary

- The owner now assigns **sports coordinators** per sport, under Content → Sports coordinators. This replaces the old Content → Sport organisers page, which assigned scorers to whole sports. The page lists each sport's coordinators with pending state and who assigned them and when, and supports assign by email and remove behind a confirmation.
- A new role `AdminRole.COORDINATOR` (wire value `coordinator`) sees the Matches and Content sections. Its Content pages are Fixtures, Events and Teams (`COORDINATOR_PAGES`). Its match visibility and score permission are limited to its `sportIds`.
- The per-match role `scorer` is now labelled **Match organiser** in the UI. The all-sports `organiser` role is no longer offered on the Roles page.
- The Roles page offers only Owner, Desk and Viewer (`grantableRoles`), matching what `setAdminRole` grants. Its default selection is Desk.
- The old scorer assignment code, strings and tests (`scorers/`, `ScorersScreen`, `assignSportScorer`, `listScorers`) are removed.
- `ARCHITECTURE.md` documents the coordinator model.

## Files changed

- **Role model and visibility** (`sharedLogic/.../model/AdminRole.kt`, `navigation/Section.kt`, `roles/RoleRules.kt`, `matches/FixtureFilter.kt`, `matches/ScoreRules.kt`):
  - `COORDINATOR` added to the enum.
  - Coordinator sees Matches and Content.
  - Coordinator's visible matches and score permission are limited to `assignedSportIds`.
  - `grantableRoles` added for the Roles page.
  - Scorer `visibleTo` logic now uses `sportIds` (see Open questions).
- **Coordinators feature** (`sharedLogic/.../coordinators/CoordinatorsStore.kt`, renamed from `ScorersStore.kt`; `shared/.../ui/content/CoordinatorsScreen.kt`, new, 364 lines): the owner's per-sport list, assign and remove, with server-confirmed outcomes. Cards use the gold era accent and an adaptive grid.
- **Auth and claims** (`sharedLogic/.../auth/AdminClaims.kt`, `AdminProfile.kt`, `AdminServices.kt`, `AuthRepository.kt`): `sportIds` claim comments updated; `coordinators` repository wired to `listCoordinators` and `assignSportCoordinator`; a pending coordinator assignment applies on first sign-in through `getMyAdminProfile`.
- **Screens and wiring** (`shared/.../ui/content/ContentScreen.kt`, `ui/shell/AppShell.kt`, `ui/auth/AuthGate.kt`, `ui/roles/RolesScreen.kt`, `App.kt`): content page and store wiring; the coordinators store is created for owners only; Roles uses `grantableRoles` and defaults to Desk.
- **Review fixes:**
  - `matches/FixtureFilter.kt`: `CatalogState.visibleTo(session)` narrows a coordinator's sports, events and teams (by the event's sport) to `assignedSportIds`; other roles are unchanged. `CatalogScreen` and `FixturesAdminScreen` take an optional `session` and apply it, so Events, Teams and the Fixtures list, form and event choices show only the coordinator's sports. `FixturesAdminScreen` also reuses `visibleTo(matches, session)` for the fixture list.
  - `SPORT_NOT_COORDINATED` maps to `Strings.error_sport_not_coordinated` in `FixtureBlockReason` (fixture save and CSV import) and in the catalogue save banner (Events, Teams).
  - `UrjaSizes.dashOn` / `dashOff` replace the hardcoded dash in `CoordinatorRow`.
  - `ARCHITECTURE.md` scoring definitions text, the `AuthGate` comments and the `ContentSnapshotTest` match organiser row are corrected.
- **Search:** the coordinators page has a search box over sport name and coordinator email (`matchesSearch` in `CoordinatorsStore.kt`).
- **Scorers removed** (`ui/content/ScorersScreen.kt`, deleted, 258 lines).
- **Strings** (`i18n/Strings.kt`, `i18n/EnglishStrings.kt`): `role_coordinator`, `coordinators_*`; `role_scorer` now reads "Match organiser".
- **Tests:**
  - `sharedLogic` `CoordinatorsTest.kt` (renamed from the scorer test).
  - `AdminClaimsTest.kt`, `AuthRepositoryTest.kt` (pending first sign-in), `FixtureFilterTest.kt` (coordinator cases, plus catalogue visibility for owner, organiser, coordinator and a coordinator with no sports), `ScoreRulesTest.kt` (coordinator cases), `FixturesTest.kt` (`SPORT_NOT_COORDINATED` message).
  - `RolesTest.kt`, `SectionVisibilityTest.kt`, `ContentSnapshotTest.kt` updated.
  - `CoordinatorsScreenUiTest.kt` (renamed from `ScorersScreenUiTest.kt`), `RolesScreenUiTest.kt`.
- **Docs:** `ARCHITECTURE.md` describes the coordinator model, replacing the scorer section.

## How to test

1. `git checkout ticket-40-sports-coordinators`
2. Run the tests:
   `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`
   Run after the review fixes: BUILD SUCCESSFUL, 0 failures. `:sharedLogic:jvmTest` 203 pass, `:sharedLogic:testAndroidHostTest` 199 pass, `:shared:jvmTest` 8 pass, `:shared:testAndroidHostTest` 8 pass, `:desktopApp:test` 45 pass, `:androidApp:assembleDebug` builds. iOS was not built (no Mac).
3. Start the URJA Users emulators (`firebase emulators:start --only auth,firestore,functions` in URJA Users) with URJA-App PR #158 and bootstrap an owner.
4. Run the Desktop admin app and sign in as the owner. Open Content → Sports coordinators, assign an email to a sport, and remove it. Check that the outcome shows only after the server confirms.
5. Sign in with a coordinator account and confirm only Matches, Fixtures, Events and Teams are reachable.

## Acceptance criteria

- [ ] **Owner assigns and removes coordinators per sport against the emulator, including a never-signed-in email that gets in on first sign-in: not met.** The code paths exist (`CoordinatorsStore`, `AuthRepository` pending check, `AuthRepositoryTest`). No emulator run was done.
- [ ] **A coordinator sees only Matches and their Content pages; owner-only pages are hidden: partly met.** Visibility is in `visibleSections` and `visibleContentPages`, with unit tests. Events, Teams and Fixtures are filtered to the coordinator's sports in the app (`CatalogState.visibleTo`, unit-tested per role); the server still enforces it.
- [ ] **Visibility rules are in `sharedLogic` with unit tests per role: met.** `Section.kt`, `FixtureFilter.kt`, `ScoreRules.kt`, `RoleRules.kt`, with tests named above.
- [ ] **Every change shows only after the server confirms; failures show the server's reason: met in code, not verified at runtime.** `CoordinatorsStore` takes its outcome from the callable.
- [ ] **Android, Desktop (and iOS if a Mac is available) build and tests pass: partly met.** Android and Desktop build and tests pass per the developer. iOS was not built (no Mac).
- [ ] **UI standards: partly met.**
  - Met in code: tokens and shared components; `Strings` for user-facing text; the Roles page uses grantable roles.
  - Not verified: light and dark themes, phone and tablet layouts, the largest font scale, keyboard behaviour, and the coordinator's own view on a device.
  - The layout uses an adaptive card grid on wide windows. The approved canvas has no desktop layout for this page (see Deviations).

## Deviations / decisions

- **Roles page offers only Owner, Desk and Viewer.** Reason: `setAdminRole` grants only those (URJA-App#156). The all-sports Organiser role is retired per the ticket's Decision 1. Default selection is Desk.
- **Wide windows show an adaptive card grid, not a side pane.** Reason: the approved canvas has no desktop layout for this page. For the PM to confirm.
- **Every sport card uses the gold accent, with no era colour and no match-count label.** Reason: there is no data for era colours or match counts on these cards. For the PM to confirm.
- **Remove is an icon button named "Remove {email} from {sport}".** Added in review (`f59a3ca`). It is not a text button.

## Open questions / follow-ups

- **Not verified:**
  - a run against the emulator (not done: URJA Users is on branch `owner-stored-check` with uncommitted changes, and starting the emulators rewrites its tracked `firestore-debug.log`; the brief forbids changes there) (assign, remove, a pending first sign-in, the coordinator's view);
  - a phone, iOS (no Mac);
  - a visual check of dark theme and the largest font scale.
- **Known issue for ticket #42:** a match organiser (`scorer`) now carries `matchIds` and no `sportIds`. `visibleTo` filters a scorer by `assignedSportIds`, so such a user sees no matches. This follows from the diff; the backend shape is in URJA-App PR #158, which this repo does not contain.
- `listCatalog` accepting coordinators is stated in the diff comments and the developer's notes. It is not verifiable from this repo.
