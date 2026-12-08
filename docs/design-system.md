# URJA Admin — Design System

Source: `ui-ux-pro-max` design pass for ticket #4 (6 Dec 2026), query *"operations admin dashboard
sports event high contrast"* with dials variance 3 / motion 2 / density 8, plus targeted `ux`,
`typography` and `jetpack-compose` searches. This file is the source of truth; the tokens in
`shared/src/commonMain/kotlin/com/khetantechnologies/urjaadmin/ui/theme/` must match it, and
`ThemeContrastTest` checks the contrast table below.

## Direction

**Style: Minimalism / Swiss, light-first, in URJA colours.** Clean, grid-based, functional, high
contrast, sans-serif, flat surfaces with 1 dp borders instead of shadows, on URJA's warm paper with
gold and brown accents. It suits an operations tool that is read in sunlight on fest day and
scanned in dense tables at a desk.

Decisions where we deliberately depart from the generated defaults:

| Generated default | Decision | Why |
|---|---|---|
| Dark mode as default | **Light theme only** for R1 | Dark UI washes out in direct sunlight; light surfaces with near-black text read best outdoors. A dark theme can be added later through the same tokens. |
| Navy/grey corporate palette | **URJA palette**: warm paper, gold, burnt-orange ink, brown nav | Product Owner decision (6 Dec 2026): the Admin app must carry the URJA brand. |
| Inter + Playfair Display (serif body) | **Platform sans-serif** (Roboto / SF Pro / system) + **platform monospace** for scores and times | Serif body text hurts dense tables. Platform fonts need no bundled files, render crisply at every size and follow the OS large-text setting. |
| Green CTA accent | **URJA gold-ink `#9A4520`** as primary | URJA brand action colour; white on it is 6.5:1. Green is reserved for success. |

**URJA colours, admin layout.** The palette comes from the URJA Users app (paper `#F8F5EE`, gold
`#D79044`, gold-ink `#9A4520`, brown `#7A4A35`), darkened where needed so every text pair passes
AA outdoors. The Admin app keeps its own dense layout and platform fonts rather than the Users
app's decorative type. URJA gold is **decorative only** (2.6:1 on paper): the sidebar uses a lighter
gold bar `#E8A75A` (3.5:1 on the selected item) and never gold text. VIRASAT maroon marks LIVE,
and a four-colour era stripe (AADI, VIRASAT, UDAAN, VIJAY) heads the sidebar.

## Colour tokens (`UrjaColors`)

| Token | Hex | Use |
|---|---|---|
| `background` | `#F8F5EE` | Page background (URJA paper) |
| `surface` | `#FFFDF8` | Cards, tables, dialogs, inputs |
| `surfaceAlt` | `#F3EDE0` | Table header, zebra rows, disabled fills |
| `textPrimary` | `#2B241B` | Headings, body |
| `textSecondary` | `#4A3F33` | Supporting text |
| `textMuted` | `#5E5245` | Captions, timestamps, placeholders |
| `textDisabled` | `#8C7E6E` | Disabled labels (WCAG 1.4.3 exempt) |
| `divider` | `#E3D8C6` | Decorative separators only |
| `outline` | `#7D6E57` | Input and control borders (≥ 3:1) |
| `primary` / `onPrimary` | `#9A4520` / `#FFFFFF` | Primary buttons, selected nav, links, focus ring |
| `primaryContainer` | `#F6E6D2` | Selected rows, UPCOMING chip |
| `danger` / `onDanger` | `#B42318` / `#FFFFFF` | Destructive buttons |
| `dangerContainer` / `dangerInk` | `#FDF0EE` / `#912018` | Error banner, field errors |
| `warningContainer` / `warningInk` / `warningBorder` | `#FFF4E0` / `#7A2E0E` / `#B54708` | Stale-data banner |
| `successContainer` / `successInk` | `#EDF6EC` / `#05603A` | Server-confirmed success |
| `live` / `onLive` | `#7B1E2B` / `#FFFFFF` | LIVE chip (VIRASAT) |
| `completedContainer` / `completedInk` | `#ECE4D2` / `#4A3F33` | COMPLETED chip |
| `navBackground` / `navContent` / `navContentMuted` | `#3B2A20` / `#F3EDE0` / `#C9B8A0` | Desktop sidebar |
| `navSelected` / `onNavSelected` / `navIndicator` | `#7A4A35` / `#FFFFFF` / `#E8A75A` | Selected sidebar item and its gold bar |
| `accentGold` | `#D79044` | URJA gold, decorative only — never text |
| `eraAadi`, `eraVirasat`, `eraUdaan`, `eraVijay` | `#8A3A18`, `#7B1E2B`, `#0F4C81`, `#2E4A6B` | Era stripe (decorative) |

### Contrast (WCAG 2.2 AA — text ≥ 4.5:1, UI components ≥ 3:1)

| Pair | Ratio |
|---|---|
| textPrimary on background / surface | 14.1 / 15.1 |
| textSecondary on surface | 10.1 |
| textMuted on background / surfaceAlt | 7.0 / 6.5 |
| outline on surface (non-text) | 4.9 |
| onPrimary on primary | 6.5 |
| primary on surface / primaryContainer | 6.4 / 5.3 |
| onDanger on danger | 6.6 |
| dangerInk on dangerContainer | 7.8 |
| warningInk on warningContainer | 8.7 |
| successInk on successContainer | 6.9 |
| onLive on live | 10.2 |
| completedInk on completedContainer | 8.1 |
| navContent / navContentMuted on navBackground | 11.7 / 7.1 |
| onNavSelected on navSelected | 7.4 |
| navIndicator on navSelected (non-text) | 3.5 |

## Typography (`UrjaTypography`)

All sizes are `sp`, so they scale with the OS font setting. Body text is never below 14 sp; 12 sp
is only for secondary metadata.

| Token | Size / line height | Weight | Use |
|---|---|---|---|
| `headline` | 24 / 32 | SemiBold | Screen title |
| `title` | 20 / 28 | SemiBold | Section, dialog title |
| `subtitle` | 16 / 24 | SemiBold | Card title, table header |
| `body` | 16 / 24 | Normal | Default text |
| `bodySmall` | 14 / 20 | Normal | Table cells, supporting text |
| `label` | 14 / 20 | Medium | Buttons, chips, nav |
| `caption` | 12 / 16 | Medium | Timestamps, helper text |
| `score` | 32 / 40 | Bold, monospace | Live scores |
| `mono` | 14 / 20 | Medium, monospace | Times, codes, IDs |

## Spacing, size and shape

- **Spacing scale (dense, 4 dp base):** `xxs 2`, `xs 4`, `sm 8`, `md 12`, `lg 16`, `xl 24`, `xxl 32`.
- **Touch target:** minimum **48 dp** for every interactive element on all platforms.
- **Table rows:** 48 dp on compact/medium widths, **40 dp** on expanded (desktop, pointer) widths.
- **Content gutters:** 16 dp compact, 24 dp medium/expanded. Forms max 720 dp wide; tables fill.
- **Radii:** `sm 4` chips, `md 8` buttons/inputs/cards/banners, `lg 12` dialogs.
- **Borders:** 1 dp; focus ring 2 dp `primary`.
- **Elevation:** none on cards; dialogs use a scrim (`textPrimary` at 40 %).

## Layout and navigation

Navigation is chosen by `navLayoutFor` in `ui/shell/Navigation.kt`:

| Device | Portrait (height ≥ width) | Landscape |
|---|---|---|
| Phone or tablet (touch) | **Bottom bar**: icon + label, max 5 items, each sharing the full width | **Rail**: the items share the full rail height |

| Desktop window width | Class | Navigation |
|---|---|---|
| < 600 dp | Compact | Bottom bar |
| 600–1023 dp | Medium | Rail |
| ≥ 1024 dp | Expanded | 240 dp sidebar with era stripe, app name and role |

The rail is `railWidth` (104 dp) wide, enough for "Announcements" on one line at 12 sp. At larger
font scales it grows to fit the longest label, up to the sidebar width; past that, labels ellipsize
and the full text stays in semantics. Labels never wrap to a second line.

Desktop window: default 1280 × 800, minimum **360 × 600**; resizing reflows through the classes
above rather than stretching a phone layout. Phone: respects safe areas and system insets.

Sections are typed (`Section` enum in `sharedLogic`) and filtered by role (`visibleSections`).
A signed-in user with no role sees the access-denied screen (see Sign-in and access screens).

## Components (`ui/components`)

| Component | Rules |
|---|---|
| `UrjaButton` (Primary, Secondary, Danger, Text) | 48 dp min height; disabled + spinner while a request is in flight (no duplicate submissions) |
| `UrjaTextField` | Visible label above the field (never placeholder-only); helper or error text below; error uses icon + text |
| `StatusChip` (UPCOMING, LIVE, COMPLETED) | Always icon + text, never colour alone |
| `UrjaCard` | Surface, 1 dp divider border, 16 dp padding |
| `DataTable` | Header row on `surfaceAlt`; scrolls horizontally on narrow widths instead of squashing |
| `ConfirmationDialog` | Title, consequence text, Cancel + Confirm; destructive actions use the Danger button |
| `ErrorBanner` | `dangerContainer`, warning icon, message + optional Retry |
| `NoticeBanner` | `warningContainer`, info icon, message; for non-error heads-up (e.g. offline role) |
| `StaleBanner` | `warningContainer`, shows "last updated" time; data stays visible underneath |
| `EmptyState`, `LoadingState` | Icon/spinner + message from i18n keys; loading announces itself |

## Sign-in and access screens (ticket #5)

`ui-ux-pro-max` pass (8 Dec 2026): `ux` searches for accessible authentication, error recovery
and loading feedback, plus `jetpack-compose` state guidance. All screens reuse the tokens above.

- **Layout:** a centred `UrjaCard` (`authCardMaxWidth` 400 dp, full width on phones) on
  `background`, headed by the era stripe. Scrolls at large font scales; respects safe areas.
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
- **Account menu:** an initial avatar (`primary` circle, content description "Account: name") at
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
  (All sports + one per sport; selected = `primaryContainer` + check icon, not colour alone).
- **List:** a lazy grid with stable keys. Cards are at least `fixtureCardMinWidth` (320 dp), so
  phones show one column and wide Desktop windows add columns instead of stretching a card.
  Each day has a full-width `title` heading with its match count in `caption`.
- **Card:** `StatusChip` + sport · stage; both teams with scores (`mono`, bold) once a match has
  started; LIVE clock text in `live`; the winner in `successInk` once completed; kickoff time
  (`mono`, IST) and venue in `textMuted`. LIVE cards are a polite live region.
- **States:** first load = `LoadingState`; first load failed = warning `EmptyState` with the typed
  reason and **Retry**; no fixtures = `EmptyState`; no search results = `EmptyState` with
  **Clear filters**. A failed refresh keeps the list and pins `StaleBanner` (with Retry) under the toolbar,
  so it stays visible however far the list is scrolled; an `ErrorBanner` is added only when the
  reason needs action (signed out, no permission, bad server data), not for plain offline.
- **Refresh:** pull-to-refresh on phones and tablets only; Desktop uses the button, so a stray
  scroll gesture never triggers a refresh.

## Match panel (ticket #7)

`ui-ux-pro-max` pass (8 Dec 2026): `ux` searches for inline field validation and error placement.
`jetpack-compose` searches for sheets and keyboard insets returned no match, so those follow the
general defaults in this document. Built from the tokens and components above.

- **Where:** tapping a fixture card opens the panel. Windows of `EXPANDED` width show it as a
  `matchPanelWidth` (400 dp) side pane beside the list, so the list stays visible; phones,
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

## Motion

Subtle only: 150–200 ms state changes, no decorative animation, no scroll reveals.

## Rules for screens

- No hard-coded colours, sizes or user-facing strings: use `UrjaTheme.colors`, `UrjaTheme.type`,
  `UrjaTheme.spacing`, `UrjaTheme.shapes` and `LocalizationRegistry.t(Strings.…)`.
- Icons come from `material-icons-core`; no emoji as icons. Icon-only controls need a content description.
- Status is never colour alone. Server-confirmed state only; failures keep last values and show `StaleBanner`.
