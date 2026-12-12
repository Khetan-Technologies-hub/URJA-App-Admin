# Handoff — Ticket #39

**Ticket:** #39 — [Design] Apply the "URJA Matchday" redesign across the admin app
**Branch:** `ticket-39-urja-matchday-redesign`, off `main` at `b31cc80`. **Design:** https://claude.ai/artifact/LRarGidyCvbkA74AfwxKms ("URJA Admin redesign").

## Summary

- The admin app now has the URJA Matchday look in two themes, **Paper** (light) and **Floodlight** (dark), and follows the system light/dark setting (`UrjaAdminTheme(dark = isSystemInDarkTheme())`).
- The Users app's fonts are bundled as Compose resources: Cinzel for screen titles, Plus Jakarta Sans for all UI, JetBrains Mono for scores, times and IDs. Material's own type roles are mapped to the same fonts, so no text falls back to the system font.
- Shared components are restyled with no shadows, 1 dp hairlines and pill chips:
  - LIVE is filled red with a dot; there is a new dashed `DraftChip`.
  - `UrjaCard` gains an optional 4 dp era rule and a dark "inverse" live card.
  - A new `StateLine` shows "Server confirmed" and "N waiting to send".
  - The shell has a new 88 dp Desktop rail and a phone bottom bar.
- **Scoreboard (#21):**
  - **Phone and narrow panes:** both scores sit at the top in one card, and you tap a team to score for it. Below is one 3-column pad; 4 and 6 are highlighted, Wicket is full width and red, and Undo is at the bottom. There are no key hints.
  - **Desktop wide panes (≥ 720 dp):** both teams' pads sit side by side, 5 columns, with key hints.
  - Every tap calls the same store actions as before.
- There are no business-logic changes: `sharedLogic/` is untouched.

## Files changed

- **Fonts** (`shared/src/commonMain/composeResources/font/`, new): `cinzel_bold`, `jakarta_medium`, `jakarta_bold`, `jetbrains_semibold`, `jetbrains_bold` (.ttf), copied from URJA Users.
- **Theme** (`shared/.../ui/theme/`):
  - `UrjaColors.kt`: `PaperUrjaColors` and `FloodlightUrjaColors` from the canvas. Adds era colours, `primaryInk`, `liveInk` and the `inverse*` tokens for the dark live card.
  - `UrjaTypography.kt`: `rememberUrjaTypography()`, because fonts load in composition. Adds the `eyebrow`, `pad`, `padLong`, `padHint`, `scoreCompact` and `brand` styles.
  - `UrjaDimens.kt`: canvas radii, 88 dp rail, chip and pad sizes, and the 720 dp side-by-side breakpoint.
  - `UrjaTheme.kt`:
    - picks the theme from the system setting;
    - sets every Material colour role from the tokens, so dark never shows light defaults;
    - maps unmapped Material type roles to Jakarta.
- **Components** (`shared/.../ui/components/`):
  - `UrjaButton`, `UrjaFilterChip`, `States`, `DataTable`: restyled to the canvas.
  - `UrjaCard`: `era` rule and `inverse` live card. It now fills the available width by default; callers narrow it with `widthIn` or `weight`. Before, 13 list and form cards (Content, Scoring, Roles, audit log) shrank to fit their text.
  - `StatusChip`: pill chips, LIVE with a dot, new `DraftChip`. Its height is a minimum with a little vertical padding, so the label isn't clipped at 2× font.
  - `Banners`: new `StateLine`.
  - `ConfirmationDialog` and `UrjaTextField` are unchanged; they pick up the new tokens.
- **Shell** (`shared/.../ui/shell/`):
  - `Navigation.kt`: rail and bottom bar. The old dark sidebar and `EraStripe` are removed.
  - `AppShell.kt`: the call site.
- **Screens:**
  - `ui/content/CatalogScreen.kt`: the selected-card highlight uses the card's `lg` corners. The status chips and ID wrap as whole items (`FlowRow`), so the ID no longer breaks mid-word at large font sizes.
  - `ui/roles/RolesScreen.kt`: the audit entry's action and time sit on one line and wrap as whole items (`FlowRow`). At 2× font the action used to shrink to one letter per line.
  - `ui/content/FixturesAdminScreen.kt`: "New fixture" and "Import CSV" wrap at 2× font instead of cutting "Import CSV".
  - `ui/matches/MatchesScreen.kt`: fixture cards get an eyebrow, chips, a top rule and the dark live card. The scoreboard pane is `weight(1.6f)` instead of a fixed width, so both pads fit side by side.
  - `ui/matches/ScoreboardPanel.kt`: the phone and Desktop layouts above. `ScoreboardPanel` and `ScoreboardSheet` take a new `desktop` flag that controls key hints. On a phone, the selected team is saved per match (`rememberSaveable(match.id)`), so a screen rotation keeps scoring for the same team; found in the manager review.
  - `ui/auth/SignInScreen.kt`, `AccessDeniedScreen.kt`, `AccountMenu.kt`: gold card rule, email ellipsis, new avatar.
  - `ui/screens/ComponentGallery.kt`: shows the era rule.
- **Tests:**
  - `shared/src/commonTest/.../ThemeContrastTest.kt`: checks about 30 text pairs at ≥ 4.5:1 in both themes, plus non-text borders.
  - `desktopApp/.../LayoutSnapshotTest.kt`: every snapshot now renders in Paper and Floodlight (`-dark.png`).
  - `desktopApp/.../ScoreboardSnapshotTest.kt` (new): renders the live scoreboard on a phone (390×844) and on Desktop (1280×800) in both themes.
  - `desktopApp/.../ContentSnapshotTest.kt` (new): renders Content (Sports, Events, Colleges, Teams, Venues, Fixtures, Scoring, Sport organisers, Check-in sites, Sample check), Roles (admins and audit log) and the Leaderboard on Desktop, tablet (`-tablet`, 800×1280) and phone (`-phone`), each also at 2× font (`-font2x`), in both themes.
  - `desktopApp/.../ScorerPortalUiTest.kt`: finds the pad button by content description `"4"` instead of the old text `"4  (4)"`. This is a structure change only.
- **Docs:** `docs/design-system.md` is rewritten for the new system and links the canvas.

## How to test

1. `git checkout ticket-39-urja-matchday-redesign`
2. Run the tests and the Android build:
   `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug --continue`
   This passed locally.
3. Open `desktopApp/build/layout-snapshots/`. It holds 226 PNGs, each screen in Paper and in Floodlight (`-dark`). Compare them with the canvas, especially `fixtures-*`, `content-*`, `roles-*`, `scoreboard-phone*`, `scoreboard-desktop*`, `sign-in-*` and `gallery-*`.
4. Run the Desktop app and switch the OS between light and dark mode; the app should follow.
5. Open a live match:
   - On Desktop: two pads with key hints.
   - On an Android phone: the one-pad layout with no hints.

## Acceptance criteria

- **Every screen matches the canvas's design system in both themes, and none uses the old styling or the system font: partly met.**
  - Met: the theme, fonts and components; the Matches list, scoreboard, sign-in and access denied screens, the shell and the gallery. All are checked in snapshots in both themes.
  - Content pages (Fixtures included), Roles, the audit log and the Leaderboard are rendered on Desktop, tablet and phone, each also at 2× font, in both themes, and checked by eye. Their code is unchanged apart from the card-width fix; they restyle through the tokens and components.
- **The phone scoreboard matches the "Live scoreboard · phone" board, with key hints only on Desktop: met with deviations** (see below). Hints are gated on `desktop`.
- **All text pairs meet 4.5:1 in both themes, and gold is never text: met.** `ThemeContrastTest` covers this.
- **No business-logic changes, and existing tests pass unchanged: met.** `sharedLogic/` is untouched. The one UI test change is a selector (`ScorerPortalUiTest`).
- **Android, Desktop (and iOS) build and tests pass, with screenshots in both themes: partly met.**
  - Android and Desktop pass.
  - iOS was not built (no Mac).
  - Snapshots are generated but not yet attached to a PR.

## Deviations / decisions

- **Fixture cards use a gold top rule, not the sport's era colour.** `AdminMatch` has no era field, and this ticket can't change `sharedLogic`. `UrjaCard(era = …)` is ready for that.
- **No press-scale animation.** Common Compose code can't read the OS reduced-motion setting, so press-scale was left out rather than ignoring the setting.
- **The phone scoreboard stays in the existing bottom sheet**, not a full-height screen. The canvas's back arrow, "Fans see this" label and "More" button are not built.
- **Missing scoreboard text.** "SCORING FOR <team>" and "Batting · tap to score" have no string keys, so they are left out rather than hardcoded. The selected team shows a primary bar and is announced as selected.
- **The Wicket style is found by id.** The full-width red Wicket button is matched by `OUT_BUTTON_ID = "wicket"`, because scoring definitions carry no "out" flag.
- **No Ctrl+Z hint**, because there is no Ctrl+Z handler.
- **Text sizes that differ from the canvas:**
  - Long pad labels ("Wide", "No ball", "Wicket") are 14 sp and wrap to 2 lines, so they fit 5 columns on a 1280 px window.
  - Phone team names wrap to 2 lines before the ellipsis.
- **Status chip text is uppercase** (LIVE, UPCOMING, COMPLETED).

## Open questions / follow-ups

- Should the phone scoreboard become a full-height screen with "Fans see this" and "More"? That needs new strings and navigation, which is new scope.
- Era colour on match cards needs an era field on matches, from backend work under #40 or later.
- iOS build and on-device check of the phone scoreboard and edge-to-edge insets.
- At 2× font, a few long labels end in "…" (e.g. "Copy from Main Gr…" on Check-in sites); that is by design.
