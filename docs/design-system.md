# URJA Admin: Design System (URJA Matchday)

Approved design canvas: https://claude.ai/artifact/LRarGidyCvbkA74AfwxKms ("URJA Admin redesign":
the design system, Matches and live scoreboard on a phone, Matches and scoreboard on Desktop,
Schedule a match on Desktop, Sports coordinators on a phone). Applied in ticket #39. This file is
the source of truth for the code; the tokens in
`shared/src/commonMain/kotlin/com/khetantechnologies/urjaadmin/ui/theme/` must match it, and
`ThemeContrastTest` checks the contrast tables below in both themes.

## Direction

**URJA Matchday**: the Users app's URJA'27 brand (warm paper, gold hairlines, four era colours,
Cinzel / Plus Jakarta Sans / JetBrains Mono) made into a calm control room where the one loud thing
is what is live. Flat surfaces, 1 dp hairlines, no shadows, 12 to 16 dp radii, 48 dp controls.

Two themes, both always defined; the app follows `isSystemInDarkTheme()`:

- **Paper** (light): page `#F8F5EE`, surface `#FFFDF8`, ink `#3D3528`, primary `#9A4520`.
- **Floodlight** (dark): ground `#16120D`, surface `#211B14`, text `#F3EDE0`, primary `#E0A15A`.

**Gold (`#D79044`, `accentGold`) is for lines and fills only, never text.** Text that must read
uses `primary`. The live match is the one loud thing: the `LIVE` chip is filled red (`live`
`#BE1E1E`, white text) with a dot, and a live fixture card uses the dark floodlight surface
(`inverseSurface`) in both themes.

## Colour tokens (`UrjaColors`: `PaperUrjaColors` / `FloodlightUrjaColors`)

| Token | Paper | Floodlight | Use |
|---|---|---|---|
| `background` | `#F8F5EE` | `#16120D` | Page |
| `surface` | `#FFFDF8` | `#211B14` | Cards, tables, dialogs, inputs |
| `surfaceAlt` | `#F3EDE0` | `#2E251B` | Table header, selected row, disabled fill |
| `textPrimary` | `#3D3528` | `#F3EDE0` | Headings, body |
| `textSecondary` | `#51463A` | `#D6CBB8` | Supporting text |
| `textMuted` | `#6A5E50` | `#B8AA94` | Captions, timestamps |
| `textDisabled` | `#8E7F66` | `#7A6D5A` | Disabled labels (exempt from 1.4.3) |
| `divider` | `#E3D8C6` | `#3A3024` | 1 dp hairlines |
| `outline` | `#8E7F66` | `#7D6E57` | Input and control borders (3:1) |
| `primary` / `onPrimary` | `#9A4520` / `#FFFFFF` | `#E0A15A` / `#16120D` | Primary buttons, links, focus ring, eyebrows |
| `primaryContainer` / `primaryInk` | `#FBEBD6` / `#7A4A35` | `#2E251B` / `#E0A15A` | UPCOMING chip, selected nav item, avatar |
| `danger` / `onDanger` | `#BE1E1E` / `#FFFFFF` | `#FF5A4F` / `#16120D` | Error borders |
| `dangerContainer` / `dangerInk` | `#F3E5E5` / `#9B1C1C` | `#3A1714` / `#FF8A80` | Remove button, error banner and text |
| `warningContainer` / `warningInk` / `warningBorder` | `#FFF4E0` / `#7A2E0E` / `#B54708` | `#2E2210` / `#F2C27A` / `#D79044` | Stale and notice banners |
| `successContainer` / `successInk` | `#EDF6EC` / `#166534` | `#14281A` / `#7BD99A` | "Server confirmed" |
| `live` / `onLive` | `#BE1E1E` / `#FFFFFF` | `#BE1E1E` / `#FFFFFF` | LIVE chip fill |
| `liveInk` | `#BE1E1E` | `#FF5A4F` | LIVE as text or dot on the page |
| `completedContainer` / `completedInk` | `#ECE4D2` / `#3D3528` | `#2E251B` / `#F3EDE0` | FINAL chip |
| `navBackground` / `navContent` / `navContentMuted` | `#FFFDF8` / `#3D3528` / `#6A5E50` | `#120F0B` / `#F3EDE0` / `#B8AA94` | Rail and bottom bar |
| `navSelected` / `onNavSelected` | `#FBEBD6` / `#7A4A35` | `#2E251B` / `#E0A15A` | Selected nav pill |
| `inverseSurface`, `onInverse`, `onInverseMuted`, `inverseDivider`, `inversePrimary`, `onInversePrimary` | `#211B14`, `#F3EDE0`, `#B8AA94`, `#3A3024`, `#E0A15A`, `#16120D` | same | The dark live card in either theme |
| `eraAadi`, `eraVirasat`, `eraUdaan`, `eraVijay` | `#8A3A18`, `#7B1E2B`, `#0F4C81`, `#4A6FA5` | same | 4 dp era top rule on a sport's cards (decorative) |
| `accentGold` | `#D79044` | `#D79044` | Lines and fills only |

Fixtures carry no era today, so fixture cards use the gold rule; a sport's era colour is used where
the sport is known (the Users app links a sport to its era).

### Contrast (WCAG 2.2 AA: text at least 4.5:1, UI components at least 3:1), checked in `ThemeContrastTest`

Every text pair is asserted in both themes; examples (Paper / Floodlight): `textPrimary` on
`background` 11.1 / 16.0, `textMuted` on `background` 5.8 / 8.2, `primary` on `surface` 6.4 / 7.6,
`primaryInk` on `primaryContainer` 6.3 / 6.7, `dangerInk` on `dangerContainer` 6.7 / 7.0,
`successInk` on `successContainer` 6.4 / 9.1, `onLive` on `live` 6.2, `outline` on `surface`
(non-text) 3.8 / 3.4.

## Typography (`UrjaTypography`, built by `rememberUrjaTypography()`)

Fonts are Compose resources in `shared/src/commonMain/composeResources/font` (copied from the
Users app): `cinzel_bold`, `jakarta_medium`, `jakarta_bold`, `jetbrains_semibold`,
`jetbrains_bold`. Sizes are `sp`, so they follow the OS font setting.

- **Cinzel 700 is for screen titles only** (`headline`).
- **Plus Jakarta Sans** for all UI.
- **JetBrains Mono** for every score, time and ID (`score`, `mono`).

| Token | Size / line height | Font | Use |
|---|---|---|---|
| `headline` | 26 / 32 | Cinzel Bold | Screen title |
| `title` | 20 / 28 | Jakarta Bold | Section, dialog, team name |
| `subtitle` | 16 / 24 | Jakarta Bold | Card title |
| `body` | 16 / 24 | Jakarta Medium | Default text |
| `bodySmall` | 14 / 20 | Jakarta Medium | Table cells, supporting text |
| `label` | 14 / 20 | Jakarta Bold | Buttons, field labels |
| `caption` | 12 / 16 | Jakarta Medium | Timestamps, helper text, chips |
| `eyebrow` | 12 / 16, tracked | Jakarta Bold | Section and sport labels, in `primary` |
| `score` | 34 / 40 | JetBrains Bold | Scores |
| `mono` | 14 / 20 | JetBrains SemiBold | Times, IDs, codes |

## Spacing, size and shape

- **Spacing:** `xxs 2`, `xs 4`, `sm 8`, `md 12`, `lg 16`, `xl 24`, `xxl 32`.
- **Touch target:** 48 dp for every interactive element on all platforms. Filter chips are drawn
  40 dp tall with a 48 dp touch target.
- **Table rows:** 48 dp compact and medium, 40 dp expanded.
- **Gutters:** 16 dp compact, 24 dp wider. Forms max 720 dp wide; tables fill.
- **Radii:** `sm 8`, `md 12` (buttons, inputs, banners, pad buttons), `lg 16` (cards, dialogs,
  tables), `pill` (chips).
- **Borders:** 1 dp hairlines; focus ring 2 dp `primary`.
- **Elevation:** none. No shadows; dialogs and sheets use a scrim.
- **Motion:** state changes only, 150 to 200 ms. Press-scale feedback is not used: Compose
  Multiplatform exposes no reduced-motion setting, so it is left out rather than ignoring it.

## Layout and navigation

Navigation is chosen by `navLayoutFor` in `ui/shell/Navigation.kt`:

| Device | Navigation |
|---|---|
| Phone or tablet, portrait | **Bottom bar**: hairline on top, icon + label, selected item in a `navSelected` pill |
| Phone or tablet, landscape; Desktop at 600 dp or wider | **Rail** (`railWidth` 88 dp): "U'27" mark in Cinzel, then stacked icon-over-label items, selected in a `navSelected` pill, hairline on the right |
| Desktop under 600 dp | Bottom bar |

Wide windows are rail + list + detail: the fixture list in the middle and the match panel or
scoreboard as the detail pane on the right. The rail grows with the font size to keep each label
on one line, and ellipsizes past that (full text stays in semantics).

Desktop window: default 1280 x 800, minimum 360 x 600; resizing reflows through the width classes.
Phone: edge to edge, with system insets applied by the shell. Long names, emails and team names
use one-line ellipsis.

Sections are typed (`Section` enum in `sharedLogic`) and filtered by role (`visibleSections`).

## Components (`ui/components`, `ui/shell`)

| Component | Rules |
|---|---|
| `UrjaButton` | 48 dp, 12 dp radius. Primary (filled `primary`), Secondary (1 dp `primary` outline), Danger (tonal: `dangerInk` on `dangerContainer`), Text. Disabled + spinner while a request is in flight |
| `UrjaTextField` | 48 dp, 12 dp radius, visible label above, helper or error below; error uses icon + text, 1 dp `outline`, `primary` when focused, `danger` on error |
| `StatusChip` | Pill 28 dp: LIVE filled red with a dot, UPCOMING (`primaryContainer`), FINAL (`completedContainer`). `DraftChip`: dashed outline. Always text, never colour alone |
| `UrjaFilterChip` | Pill; selected = ink fill (`textPrimary`) with a check |
| `UrjaCard` | `surface`, 1 dp hairline, 16 dp radius, 16 dp padding. `era` adds a 4 dp era-colour top rule; `inverse` is the dark live card |
| `StateLine` | One line of sync state: "Server confirmed" (`successInk`, check) or "N waiting to send" (`primary`); a polite live region |
| `ErrorBanner`, `NoticeBanner`, `StaleBanner` | Tinted container, 1 dp border, icon + message + optional Retry |
| `DataTable` | Header row on `surfaceAlt` in `eyebrow`; scrolls horizontally instead of squashing |
| `ConfirmationDialog` | 16 dp radius, title, consequence text, Cancel + Confirm; destructive uses Danger |
| `EmptyState`, `LoadingState` | Icon in a `primaryContainer` circle / spinner + message; loading announces itself |
| `Rail`, `Sidebar`, `BottomBar` | See Layout and navigation |

## Live scoreboard (`ScoreboardPanel`)

Score actions are unchanged; only the layout differs. The layout follows the width the panel gets
(`scoreboardSideBySideMin`, 720 dp):

- **Phone and narrow panes:** both scores at the top in one card; tap a team to choose which team
  you score for (selected row: `surfaceAlt` with a `primary` bar, announced as selected). One
  3-column pad below: boundary buttons (4 and above on the main counter) in `primary`, the wicket
  button full width in the danger tint, Undo at the bottom. No keyboard hints on touch.
- **Wide (Desktop):** both teams' pads side by side, 5 columns, each button with its key hint
  (`X` for the first team, shift + `X` for the second), and the shortcut line under Undo.
- A "Server confirmed" `StateLine` shows the last server-confirmed score and time apart from taps;
  "N waiting to send" shows scores not yet sent.

## Sign-in and access screens (ticket #5)

`ui-ux-pro-max` pass (8 Dec 2026): `ux` searches for accessible authentication, error recovery
and loading feedback, plus `jetpack-compose` state guidance. All screens reuse the tokens above.

- **Layout:** a centred `UrjaCard` (`authCardMaxWidth` 400 dp, full width on phones) on
  `background`, topped by the gold era rule. Scrolls at large font scales; respects safe areas.
- **Sign-in:** app name (`headline`), one line of `body`, and one full-width Primary
  "Continue with Google". No password field, so nothing to memorise or transcribe (WCAG 2.2
  accessible authentication). Desktop adds a caption that the browser opens.
- **In progress:** the button shows its spinner and is disabled (no duplicate sign-ins). Desktop
  shows "Waiting for your browser" with a Text **Cancel**. A cold-start restore shows
  `LoadingState` ("Checking your session…"), never a flash of the sign-in card.
- **Errors:** each `SignInError` has one actionable message in an `ErrorBanner` (live region).
  A cancelled sign-in is shown quietly as muted text, not as an error.
- **Access denied:** lock + "No admin access", what to do next, the signed-in email in `mono`
  (wrong-account mistakes are obvious), Primary **Check again** (forces a token refresh) and
  Secondary **Sign out**. No navigation is shown.
- **Account menu:** an initial avatar (`primaryContainer` circle with a gold ring, content description "Account: name") at
  the end of the top bar opens name, email, role and **Sign out**, which asks for confirmation.
  When the role comes from a cached token offline, a `NoticeBanner` under the top bar says so.
- **Google mark:** `material-icons-core` has no Google logo, so the button uses the account icon.
  Swap in the official Google "G" asset if strict Google branding is required.

## Fixture list (ticket #6)

`ui-ux-pro-max` pass (8 Dec 2026): `ux` searches for pull-to-refresh, empty search results and
sticky headers, plus `jetpack-compose` list guidance. Built from the tokens and components above.

- **Toolbar:** labelled search field ("Search teams or sports", capped at `formMaxWidth`), a
  48 dp refresh icon button (spinner and disabled while a refresh runs), the last server update in
  `caption` ("Updated 10:22 AM IST", always IST), and horizontally scrolling sport filter chips
  (All sports + one per sport; selected = ink pill + check icon, not colour alone).
- **List:** a lazy grid with stable keys. Cards are at least `fixtureCardMinWidth` (320 dp), so
  phones show one column and wide Desktop windows add columns instead of stretching a card.
  Each day has a full-width `title` heading with its match count in `caption`.
- **Card:** sport · stage eyebrow + `StatusChip` (+ `DraftChip`) over a 4 dp rule; a LIVE card is the dark floodlight card; both teams with scores (`mono`, bold) once a match has
  started; LIVE clock text in `live`; the winner in `successInk` once completed; kickoff time
  (`mono`, IST) and venue in `textMuted`. LIVE cards are a polite live region.
- **States:** first load = `LoadingState`; first load failed = warning `EmptyState` with the typed
  reason and **Retry**; no fixtures = `EmptyState`; no search results = `EmptyState` with
  **Clear filters**. A failed refresh keeps the list and pins `StaleBanner` (with Retry) under the toolbar,
  so it stays visible however far the list is scrolled; an `ErrorBanner` is added only when the
  reason needs action (signed out, no permission, bad server data), not for plain offline.
- **Refresh:** pull-to-refresh on phones and tablets only; Desktop uses the button, so a stray
  scroll gesture never triggers a refresh.

## Schedule (ticket #41)

Built to the Manager-approved "Schedule a match on Desktop" mockup (1440 x 900), from the tokens
and components above; no hex values.

- **Navigation:** Schedule is a top-level section after Matches (`Icons.AutoMirrored.Filled.List`).
- **List pane (`schedulePaneWidth`, 400 dp):** header with the screen title in `headline`
  (Cinzel) and a primary **New match** button with a plus icon (an owner/coordinator on Desktop also
  gets a text **Import CSV** button). A coordinator sees a `liveDot`-sized primary dot and
  "Cricket - you coordinate this sport"; an owner sees sport filter chips instead. Days are
  `eyebrow` headings in `primaryInk` ("DAY 2 - WED 11 DEC"). A fixture card (`UrjaCard`) has the
  teams in `subtitle`, "Stage - Venue (- draft)" in `bodySmall`, and the IST time in `mono` on the
  right; the open card has a `selectedBorder` (2 dp) in `primary`. Empty = `UrjaDashedCard`
  ("No Cricket matches yet.").
- **Form pane:** title is the stage name with a `DraftChip` while unpublished. Two columns on
  medium and wide windows, one on compact: Event, Stage, Team A, Team B, Venue, Kick-off (IST),
  then Fest day and Length (not in the mockup, but the server requires them), a Streamed switch and
  the Bonus questions cards. Pick-one fields are `UrjaDropdownField` (an M3 exposed dropdown styled
  like `UrjaTextField`, 48 dp tall, 12 dp radius). The kick-off is a field showing
  "Wed 11 Dec - 04:30 PM" in `mono`; tapping it opens the Material 3 date picker then time picker,
  always read as IST. Errors sit under the field the server names (`danger` border, icon and text in
  `dangerInk`); an error naming no field is an `ErrorBanner` at the top.
- **Bottom row:** "Publish to the Users app" checkbox, **Cancel** (secondary) and **Save match**
  (primary, spinner while saving, disabled while a save runs).
- **Import panel:** choose file (Desktop) or paste, **Check with the server**, the dry-run diff in
  `mono`, then **Import N fixtures** (enabled only after a valid dry run of these rows) and a
  `ConfirmationDialog`.
- **Narrow windows:** list and form are separate full screens with a back arrow; phones show a
  `NoticeBanner` that CSV import is for Desktop.
- **Deviations from the mockup:** the Match organisers section is ticket #42 and is not built; the
  fixture ID is generated from the stage instead of typed; Fest day and Length fields are added.

## Match panel (ticket #7)

`ui-ux-pro-max` pass (8 Dec 2026): `ux` searches for inline field validation and error placement.
`jetpack-compose` searches for sheets and keyboard insets returned no match, so those follow the
general defaults in this document. Built from the tokens and components above.

- **Where:** tapping a fixture card opens the panel. Windows of `EXPANDED` width show it as a
  side pane beside the list (`matchPanelWidth`, 400 dp; the scoreboard takes a wider pane), so the list stays visible; phones,
  tablets and narrower windows use a full-height bottom sheet with IME padding.
- **Header:** `StatusChip` + sport · stage and a 48 dp close button ("Close match actions").
- **Current score:** team names in `subtitle`, scores in `score`, kickoff in `mono` IST; a polite
  live region.
- **Confirmation:** after the server confirms, a `successInk` check line ("Server confirmed 42 – 38
  at 10:22 AM IST"). After a later failure it becomes a stale notice ("Last confirmed … The latest
  update didn't go through.") and an `ErrorBanner` gives the typed reason, plus the server's
  message for refused transitions or scores.
- **Upcoming:** one full-width Primary **Start match** that opens `ConfirmationDialog` listing the
  effects (predictions lock, check-in opens, every device gets a push). The dialog is locked while
  the request runs and closes when the server answers.
- **Live:** "Update live score" heading, a push warning `NoticeBanner`, two `UrjaTextField`s
  labelled by team short name with helper text, the shared rule's error under each field once
  edited, and a full-width **Post score**. Enter/Send on the second field submits (Desktop
  keyboard). Fields and button are disabled with a spinner while a request is in flight.
- **Completed / no permission:** read-only text, no actions.
- **In flight:** the sheet cannot be swiped away and the close button does nothing until the
  server answers, so an outcome is never missed. Requests run in the fixture screen's scope.

## Rules for screens

- No hard-coded colours, sizes or user-facing strings: use `UrjaTheme.colors`, `UrjaTheme.type`,
  `UrjaTheme.spacing`, `UrjaTheme.shapes` and `LocalizationRegistry.t(Strings.…)`.
- Icons come from `material-icons-core`; no emoji as icons. Icon-only controls need a content description.
- Status is never colour alone. Server-confirmed state only; failures keep last values and show `StaleBanner`.
