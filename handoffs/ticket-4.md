# Handoff — Ticket #4

**Ticket:** #4 — [Core] Build the design system and app shell with ui-ux-pro-max
**Branch:** `ticket-4-design-system` (base `main`)

## Summary

This ticket adds URJA Admin's visual foundation and navigation frame, built from a `ui-ux-pro-max`
design pass that is recorded in `docs/design-system.md`.

- **Theme:** tokens in `shared/ui/theme` (colour, type, spacing, sizes, shapes) in the **URJA
  palette**: warm paper, gold, burnt-orange primary, brown sidebar with a gold selected bar.
  Everything is tuned for WCAG AA outdoors. `UrjaAdminTheme` maps the tokens onto Material 3.
- **Components:** core components in `shared/ui/components`: buttons with an in-flight state,
  text field, UPCOMING/LIVE/COMPLETED status chip, card, data table, confirmation dialog,
  error/stale banners, and empty/loading states.
- **Shell:** `AppShell` chooses the navigation from the window width:
  - bottom bar below 600 dp
  - navigation rail from 600 to 1023 dp
  - sidebar from 1024 dp
- **Roles:** sections are filtered by role through `visibleSections(role)` in `sharedLogic`. An
  account with no role sees an access-denied state.
- **Role preview (temporary):** the role is a stub you can switch from the top bar until sign-in
  lands.
- **Sample screen:** a component gallery shows every component.
- **Desktop window:** opens at 1280 × 800, with a minimum size of 360 × 600.
- **Text:** all user-facing text comes from new i18n keys in `sharedLogic`.

## Files changed

**Design documentation**
- `docs/design-system.md`: the design summary from `ui-ux-pro-max` (direction, tokens, contrast
  table, layout breakpoints, component rules). This is the source of truth the code must match.

**sharedLogic: models, navigation rules, i18n**
- `model/AdminRole.kt`: the five roles from spec §4.2, mapped from the `role` claim, with label keys.
- `model/MatchStatus.kt`: UPCOMING / LIVE / COMPLETED (spec §5.9), with label keys.
- `model/UserSession.kt`: adds an optional `role` for when sign-in lands.
- `navigation/Section.kt`: the typed `Section` enum and the `visibleSections(role)` visibility
  rule, shared so the UI and any later use cases use one rule.
- `i18n/Strings.kt`, `i18n/EnglishStrings.kt`: keys and English text for sections, roles, status,
  actions, banners, access denied and the gallery's sample content.
- Tests:
  - `commonTest/.../SectionVisibilityTest.kt`: per-role visibility, "no role sees nothing", at most
    five items, claim mapping, label keys.
  - `jvmTest/.../StringsCoverageTest.kt`: every declared key has English text.

**shared: theme**
- `ui/theme/UrjaColors.kt`: the URJA palette tokens (paper `#F8F5EE`, gold-ink primary `#9A4520`,
  brown nav `#3B2A20`, gold nav indicator, VIRASAT for LIVE, era stripe). URJA gold `#D79044` is
  decorative only.
- `ui/theme/UrjaTypography.kt`: type scale in `sp`, using platform sans-serif and monospace fonts.
- `ui/theme/UrjaDimens.kt`: spacing scale, sizes (48 dp touch target, row heights, breakpoints)
  and shapes.
- `ui/theme/UrjaTheme.kt`:
  - the `UrjaTheme` token accessors and the `UrjaAdminTheme` wrapper over Material 3
  - `WindowWidthClass` and `widthClassFor`
  - `LocalWindowWidthClass`
- `commonTest/.../ThemeContrastTest.kt`:
  - text pairs are at least 4.5:1
  - borders and the focus colour are at least 3:1
  - touch targets are at least 48 dp
  - breakpoints

**shared: components**
- `ui/components/UrjaButton.kt`: Primary / Secondary / Danger / Text variants. The `loading` state
  disables the button and shows a spinner, which prevents duplicate submissions.
- `ui/components/UrjaTextField.kt`:
  - the label is visible above the field
  - helper text goes below
  - errors show an icon plus text, with error semantics
- `ui/components/StatusChip.kt`: always icon or dot plus text, never colour alone.
- `ui/components/UrjaCard.kt`: flat bordered surface, optionally clickable.
- `ui/components/DataTable.kt`:
  - rows are 40 dp on expanded widths and 48 dp otherwise
  - scrolls sideways when the columns don't fit
- `ui/components/ConfirmationDialog.kt`: a Danger or Primary confirm button. It can't be
  dismissed or submitted again while confirming.
- `ui/components/Banners.kt`: `ErrorBanner` and `StaleBanner` (shows the last-updated time), each
  with optional Retry and a polite live region.
- `ui/components/States.kt`: `EmptyState` and `LoadingState`.

**shared: shell and screens**
- `ui/shell/AppShell.kt`:
  - adaptive scaffold with role-filtered sections, a placeholder per section and the access-denied
    state
  - top bar with the role-preview menu and a link to the gallery
- `ui/shell/Navigation.kt`: `Sidebar` (with era stripe, app name and role), `Rail`, `BottomBar`,
  and the section icons.
- `ui/screens/ComponentGallery.kt`: sample screen that shows every component.
- `App.kt`: now `UrjaAdminTheme { AppShell(...) }`, with a `previewRole` parameter (default
  `OWNER`).

**Build and platforms**
- `gradle/libs.versions.toml`, `shared/build.gradle.kts`: add `material-icons-core` 1.7.3, the same
  icon family the URJA Users app uses.
- `desktopApp/.../main.kt`: 1280 × 800 default window, 360 × 600 minimum, resizable.
- `desktopApp/build.gradle.kts`: test dependencies (kotlin-test, foundation,
  `compose.desktop.currentOs`).
- `desktopApp/src/test/.../LayoutSnapshotTest.kt`: renders the shell and gallery offscreen and
  writes PNGs to `desktopApp/build/layout-snapshots/`:
  - shell at phone, tablet, desktop and minimum-window sizes, plus phone at 2× font
  - the scorer role and the no-role state
  - the gallery on phone (also at 2× font) and on desktop

## How to test

1. `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test`
   Expect BUILD SUCCESSFUL. The snapshot PNGs appear in `desktopApp/build/layout-snapshots/`.
2. `./gradlew :desktopApp:run`
   - Drag the window narrower: the sidebar becomes a rail below 1024 dp wide, then a bottom bar
     below 600 dp.
   - Check that the window can't be made smaller than 360 × 600.
   - Use the "Preview as" menu to switch roles:
     - Scorer sees only Matches.
     - Desk sees only Redemption.
     - "No role" shows "No admin access".
   - Click the wrench icon to open the component gallery, then click "Show confirmation" to open
     the dialog.
3. `./gradlew :androidApp:assembleDebug`, then install on a phone or emulator.
   - Check the bottom bar and the gallery.
   - Set the system font size to the largest setting and check that the text scales.
4. iOS: open `iosApp` in Xcode on macOS and run it. **Not tested on this ticket** (see below).

## Acceptance criteria

- [x] **A design summary from `ui-ux-pro-max` is committed, and the tokens in code match it.**
  Met. `docs/design-system.md` holds the token tables, and `UrjaColors`, `UrjaTypography` and
  `UrjaDimens` use the same values. `ThemeContrastTest` checks the contrast pairs.
- [~] **Components render on Android, iOS and Desktop, with previews or a sample screen.**
  Partly met. The sample screen is `ComponentGallery`, reachable from the top bar.
  - Desktop: rendered (snapshot test).
  - Android: compiles, and the APK builds.
  - iOS: not built. It needs macOS/Xcode, which this Windows machine doesn't have.
- [~] **The shell navigates between placeholder sections on all three targets; Desktop reflows
  when resized instead of stretching a phone layout.**
  Partly met.
  - Desktop reflow is verified by the snapshots at 1280, 800, 390 and 360 widths.
  - The Android APK builds, but it was not run on a device in this session.
  - iOS was not built.
- [x] **Text meets WCAG AA contrast and works with large font settings.**
  Met.
  - All text pairs are at least 4.5:1 (checked by test).
  - Type sizes are in `sp`.
  - The 2× font-scale snapshots render without breaking the layout. Long bottom-bar labels
    shorten with "…" at 2×.
- [x] **No hard-coded colours, sizes or user-facing strings in screens.**
  Met. A grep of `ui/components`, `ui/shell`, `ui/screens` and `App.kt` finds no `Color(0x…)`,
  `N.dp`, `N.sp` or string literals in `Text`. `main.kt` keeps its window sizes as named
  constants that reference the design doc.

## Deviations / decisions

- **The URJA palette replaces the ticket's "don't copy the Users app":** the Product Owner decided
  on 6 Dec 2026 that the Admin app must use URJA colours, with the admin layout kept. The palette
  comes from the Users app's paper and gold, with text colours darkened to pass AA. The fonts and
  layout stay admin-specific.
- **Scoreboard and scorer assignment are out of this ticket:** the PO asked for:
  - a per-sport scoreboard whose buttons the admin defines
  - admin assigning a sport to scorer emails
  - a scorer portal

  These were split into new ticket drafts in `tickets/`, which aren't created on GitHub yet. Per-sport
  assignment changes spec §4.2, which assigns scorers per match.

- **Light theme only, not the generated dark default:** dark UI washes out in sunlight on fest day.
  A dark theme can be added later through the same `UrjaColors` tokens.
- **Platform fonts, not Inter + Playfair:** a serif body font hurts dense tables, and platform
  fonts need no bundled files and follow the OS text size.
- **Role is a local preview:** sign-in hasn't landed, so a "Preview as" menu in the top bar (default
  Owner) stands in for the `role` claim. It should be removed once sign-in supplies the real role.
- **R1 section list:** Matches, Announcements, Leaderboard, Redemption, Roles. Visibility per role
  follows spec §4.2:
  | Role | Sections |
  |---|---|
  | owner | all |
  | organiser | all except Roles |
  | scorer | Matches |
  | desk | Redemption |
  | viewer | Matches, Leaderboard |
- **Layout verification:** an offscreen snapshot test replaces a manual Desktop click-through, so
  the check can be repeated.
- **`app_name` is still "URJA Organiser"**, the existing string. The spec now calls the app "URJA
  Admin". I didn't rename it because that's outside this ticket's scope.

## Open questions / follow-ups

1. **iOS** must be built and run on macOS/Xcode before this can count as done on all three targets.
2. **Android** should be checked on a device or emulator with the largest system font. Only the
   build was verified.
3. **Role preview:** remove `RolePreviewMenu` and the `previewRole` default when sign-in lands.
4. **App name:** the PO should confirm whether `app_name` should become "URJA Admin".
5. **`DataTable` performance:** it renders every row. Long lists in later tickets should be paged,
   or the table should move to a lazy version.
6. **Bottom-bar labels at very large font sizes** shorten with "…". Shorter labels or
   selected-only labels could be considered if this is a problem on the day.
7. **New tickets to create:** after PO review, create these on GitHub:
   - `tickets/draft-sport-scoring-setup.md`
   - `tickets/draft-assign-sport-scorers.md`
   - `tickets/draft-scorer-portal.md`

   #7's keypad presets and §4.2's per-match `scorerUids` then need updating to match.
8. **Streaming from the ground laptop:** the PO described a camera connected to the scorer's
   laptop, with that scorer streaming the match. The spec has no streaming provider yet (time-boxed
   spike), and it doesn't say whether the Admin app itself does the streaming or another tool such
   as OBS does. This needs a decision and its own ticket.
9. **Primary and Danger buttons are both warm reds** (`#9A4520` and `#B42318`). They differ in
   label, and destructive actions always go through a confirmation dialog. The PO should confirm
   this is clear enough.
