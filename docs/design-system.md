# URJA Admin — Design System

Source: `ui-ux-pro-max` design pass for ticket #4 (6 Dec 2026), query *"operations admin dashboard
sports event high contrast"* with dials variance 3 / motion 2 / density 8, plus targeted `ux`,
`typography` and `jetpack-compose` searches. This file is the source of truth; the tokens in
`shared/src/commonMain/kotlin/com/khetantechnologies/urjaadmin/ui/theme/` must match it, and
`ThemeContrastTest` checks the contrast table below.

## Direction

**Style: Minimalism / Swiss, light-first.** Clean, grid-based, functional, high contrast, sans-serif,
flat surfaces with 1 dp borders instead of shadows. It suits an operations tool that is read in
sunlight on fest day and scanned in dense tables at a desk.

Decisions where we deliberately depart from the generated defaults:

| Generated default | Decision | Why |
|---|---|---|
| Dark mode as default | **Light theme only** for R1 | Dark UI washes out in direct sunlight; light surfaces with near-black text read best outdoors. A dark theme can be added later through the same tokens. |
| Inter + Playfair Display (serif body) | **Platform sans-serif** (Roboto / SF Pro / system) + **platform monospace** for scores and times | Serif body text hurts dense tables. Platform fonts need no bundled files, render crisply at every size and follow the OS large-text setting. |
| Green CTA accent | **UDAAN blue `#0F4C81`** as primary | Ties the app to the URJA brand; white on it is 8.9:1. Green is reserved for success. |

**Brand without copying the Users app.** The Users app is warm paper and gold. The Admin app uses
a cool slate neutral substrate and carries the brand only through the **four era accents**: UDAAN
blue as the action colour, VIRASAT maroon for LIVE, and a four-colour era stripe (AADI, VIRASAT,
UDAAN, VIJAY) on the navigation header.

## Colour tokens (`UrjaColors`)

| Token | Hex | Use |
|---|---|---|
| `background` | `#F8FAFC` | Page background |
| `surface` | `#FFFFFF` | Cards, tables, dialogs, inputs |
| `surfaceAlt` | `#F1F5F9` | Table header, zebra rows, disabled fills |
| `textPrimary` | `#0F172A` | Headings, body |
| `textSecondary` | `#334155` | Supporting text |
| `textMuted` | `#475569` | Captions, timestamps, placeholders |
| `textDisabled` | `#64748B` | Disabled labels (WCAG 1.4.3 exempt) |
| `divider` | `#CBD5E1` | Decorative separators only |
| `outline` | `#64748B` | Input and control borders (≥ 3:1) |
| `primary` / `onPrimary` | `#0F4C81` / `#FFFFFF` | Primary buttons, selected nav, links, focus ring |
| `primaryContainer` | `#E0ECF7` | Selected rows, UPCOMING chip |
| `danger` / `onDanger` | `#B42318` / `#FFFFFF` | Destructive buttons |
| `dangerContainer` / `dangerInk` | `#FEF3F2` / `#912018` | Error banner, field errors |
| `warningContainer` / `warningInk` / `warningBorder` | `#FFFAEB` / `#7A2E0E` / `#B54708` | Stale-data banner |
| `successContainer` / `successInk` | `#ECFDF3` / `#05603A` | Server-confirmed success |
| `live` / `onLive` | `#7B1E2B` / `#FFFFFF` | LIVE chip (VIRASAT) |
| `completedContainer` / `completedInk` | `#E2E8F0` / `#334155` | COMPLETED chip |
| `navBackground` / `navContent` / `navContentMuted` | `#0F172A` / `#E2E8F0` / `#94A3B8` | Desktop sidebar |
| `navSelected` / `onNavSelected` | `#1E3A5F` / `#FFFFFF` | Selected sidebar item |
| `eraAadi`, `eraVirasat`, `eraUdaan`, `eraVijay` | `#8A3A18`, `#7B1E2B`, `#0F4C81`, `#2E4A6B` | Era stripe (decorative) |

### Contrast (WCAG 2.2 AA — text ≥ 4.5:1, UI components ≥ 3:1)

| Pair | Ratio |
|---|---|
| textPrimary on background | 17.1 |
| textSecondary on surface | 10.4 |
| textMuted on background / surfaceAlt | 7.2 / 6.9 |
| outline on surface (non-text) | 4.8 |
| onPrimary on primary | 8.9 |
| primary on primaryContainer | 7.4 |
| onDanger on danger | 6.6 |
| dangerInk on dangerContainer | 8.0 |
| warningInk on warningContainer | 9.1 |
| successInk on successContainer | 7.3 |
| onLive on live | 10.2 |
| completedInk on completedContainer | 8.4 |
| navContent / navContentMuted on navBackground | 14.5 / 7.0 |
| onNavSelected on navSelected | 11.5 |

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

| Window width | Class | Navigation |
|---|---|---|
| < 600 dp | Compact (phone) | Bottom bar, icon + label, max 5 items |
| 600–1023 dp | Medium (tablet, narrow desktop) | Navigation rail, icon + label |
| ≥ 1024 dp | Expanded (desktop) | 240 dp sidebar with era stripe, app name and role |

Desktop window: default 1280 × 800, minimum **360 × 600**; resizing reflows through the classes
above rather than stretching a phone layout. Phone: respects safe areas and system insets.

Sections are typed (`Section` enum in `sharedLogic`) and filtered by role (`visibleSections`).
A signed-in user with no role sees an access-denied state.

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
| `StaleBanner` | `warningContainer`, shows "last updated" time; data stays visible underneath |
| `EmptyState`, `LoadingState` | Icon/spinner + message from i18n keys; loading announces itself |

## Motion

Subtle only: 150–200 ms state changes, no decorative animation, no scroll reveals.

## Rules for screens

- No hard-coded colours, sizes or user-facing strings: use `UrjaTheme.colors`, `UrjaTheme.type`,
  `UrjaTheme.spacing`, `UrjaTheme.shapes` and `LocalizationRegistry.t(Strings.…)`.
- Icons come from `material-icons-core`; no emoji as icons. Icon-only controls need a content description.
- Status is never colour alone. Server-confirmed state only; failures keep last values and show `StaleBanner`.
