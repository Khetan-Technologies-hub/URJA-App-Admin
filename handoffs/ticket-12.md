# Handoff — Ticket #12

**Ticket:** #12 — [Content] Manage sports, events, colleges, teams and venues
**Branch:** `ticket-12-catalogue`, **stacked on `ticket-18-roles-audit-log`** (PR #27). It reuses #18's shared callable error mapping, JSON helpers, `AdminPlatform`, `UrjaFilterChip` and IST date formatting. Merge #27 first.
**Backend:** URJA-App#96 (merged): `listCatalog`, `upsertSport`, `upsertEvent`, `upsertCollege`, `upsertTeam`, `upsertVenue`.

## Summary

A new **Content** section (owner and organiser) lists pages: Sports, Events, Colleges, Teams, Venues and, for owners, Roles (from #18).

Each catalogue page:
- lists every record, drafts included, searchable by name or ID;
- shows a **Draft / Published** flag and a **Sample** flag on each row;
- opens an editor: beside the list on wide Desktop windows, full screen elsewhere.

The editor:
- **New** asks for an ID, pre-filled with the suggested prefix (`ev_`, `v_`, `col_`, `team_`). After saving, the ID is shown as fixed and can't be changed.
- Every field follows shared rules that mirror the server: lengths, patterns, ranges, choices, links to existing records, https links, IST date-times, min ≤ max team size, and registration closing after it opens. Errors show under each field.
- Unpublish: turn off **Published** and save. Nothing is ever deleted.
- A save shows as done only after the server confirms ("Created …", "Saved …" or "Nothing changed …"). A server refusal shows its message and marks the field it names.
- On Android and iOS, a venue has **Use my current location**, which fills latitude and longitude.

## Files changed

**Navigation**
- `sharedLogic/.../navigation/Section.kt`:
  - `Section.ROLES` is replaced by `Section.CONTENT`, for owners and organisers;
  - new `ContentPage` and `visibleContentPages(role)`; `ROLES` is an owner-only page.
- `shared/.../ui/shell/Navigation.kt`: Content icon. `ui/shell/AppShell.kt` shows `ContentScreen`.

**Shared logic — `sharedLogic/.../catalog/`** (new)
- `CatalogSchema.kt`: `CatalogKind` (collection, callable, ID prefix), `FieldType`, `CatalogField`, and the field list per kind from the backend README, plus the common `published`, `isSample` and `sortOrder` fields.
- `CatalogForm.kt`:
  - `CatalogRecord`, `FieldBlockReason`, `FieldProblem`;
  - `defaults`, `toRaw` (record → form text), `validate` (fields, ID, cross-field rules) and `payload` (create: all values; edit: changed fields only, `null` clears);
  - players are one per line, `name | jersey | role`; lists are comma-separated;
  - `eligibility.gender` and `eligibility.collegeIds` are folded into one `eligibility` object.
- `CatalogStore.kt`: `CatalogRepository`, `CallableCatalogRepository`, `CatalogState`, `SaveOutcome` and `CatalogStore` (one save at a time, reload after a confirmed save, stale on load failure, keeps the server's field name).
- `location/CurrentLocationSource.kt` (new): `LocationResult` and `CurrentLocationSource`.
- `auth/AdminServices.kt`: `catalog`. `i18n/*`: 111 keys.

**Shared UI — `shared/.../ui/content/`** (new)
- `ContentScreen.kt`: the page list and the open page with a back control.
- `CatalogScreen.kt`: the list, editor and field inputs:
  - text, number and list fields use `UrjaTextField`;
  - booleans are switch rows with 48 dp targets;
  - choices and links are chips, with links showing record names;
  - the venue location button.
- `App.kt`, `ui/auth/AuthGate.kt`: pass `catalog` and `location`; a `CatalogStore` is built per signed-in owner or organiser.

**Platforms**
- Android: `AndroidCurrentLocation.kt` (permission at the point of use, one `LocationManager` fix, 20 s timeout), passed from `MainActivity`; fine and coarse location permissions in the manifest.
- iOS: `shared/src/iosMain/.../IosCurrentLocation.kt` (`CLLocationManager`, when-in-use), passed from `MainViewController`; `NSLocationWhenInUseUsageDescription` added to `Info.plist`. **Not compiled here** (no Mac).
- Desktop: no location source, so the button isn't shown; a hint explains how to copy coordinates from Google Maps.

**Tests**
- `sharedLogic/.../catalog/CatalogTest.kt` (10 tests):
  - a valid record of each kind;
  - required, length, pattern, range, choice, https, domain and repeated-item rules;
  - links, min > max, closes-before-opens, bad or duplicate IDs, bad player lines and over 50 players;
  - create and edit payloads (only changed fields; `null` clears), and players round-tripping;
  - the repository's request body and a mismatched-ID answer;
  - the store saving then reloading, a refusal keeping `details.field`, and a blocked duplicate ID without a call.
- `navigation/SectionVisibilityTest.kt`, `auth/AdminClaimsTest.kt`: updated for `ContentPage`, plus a new test that only owners and organisers see content.
- `desktopApp/.../CatalogScreenUiTest.kt`: through the real screen, create a sport (the payload is checked), see it confirmed, then publish it and check only `published` is sent; a sample record shows its flag.

**Docs:** `ARCHITECTURE.md` "Content section and catalogue (ticket #12)".

## How to test

1. `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass.
2. Manual, with URJA Users' emulators (`npm run seed:catalog` loads the sample catalogue) and an organiser account:
   - Content → Sports: the sample sports show **Sample** and **Published**.
   - Create a sport, then an event linked to it and a venue; create a team with players.
   - Turn off Published on one and save.
   - Try invalid input (short name `C`, min team 16 > max 15, a deadline without a zone): each field explains itself, and Save stays blocked.
   - On an Android phone, edit a venue → **Use my current location** → allow; latitude and longitude fill in.

## Acceptance criteria

- [x] **Each entity can be created, edited and unpublished; IDs are immutable after creation.** Met. All five kinds go through one shared editor. Unpublish is the Published switch; the ID field exists only for new records. Covered by the UI test (sport) and payload tests (venue edit).
- [x] **Validation is shared and unit-tested; the server stays authoritative.** Met. `CatalogForm` is in `sharedLogic` with 10 tests; server refusals are shown with their message and field.
- [x] **Sample records are clearly marked.** Met: a **Sample** flag in the list and a notice in the editor.
- Scope items not met: the **map picker** (see decision 1).

## Deviations / decisions (made without the Manager)

1. **No map picker.** It needs a maps SDK on three platforms (Google Maps on Android/iOS; nothing ready-made for Compose Desktop), API keys, and a product decision on the provider. Coordinates are typed or filled by **Use my current location** (Android/iOS), and the editor explains how to copy them from Google Maps. Please decide whether a map picker is still wanted.
2. **Roles moved into the Content section.** Adding Content as a sixth section would break the five-section rule for owners (`bottomBarNeverExceedsFiveItems`). Roles (#18) is now an owner-only page inside Content.
3. **One generic, schema-driven editor** for all five kinds, so the rules live in one place (`CatalogSchema` / `CatalogForm`), rather than five hand-built forms.
4. **Compact inputs for complex fields:**
   - lists (email domains, sports hosted, eligible colleges) are comma-separated;
   - players are one per line as `name | jersey | role`;
   - registration times are shown and typed in IST as `2027-02-19 09:00` (spec §3.6, §12) and sent as ISO-8601 with `+05:30`; a full ISO value with a zone is also accepted.

   A date picker and a player table would be nicer; not built here.
5. **Links are chips listing every record of the target kind.** That suits the tens of records the fest has. A search picker would be needed if lists grow large.
6. **Stacked on #18** for its shared helpers (see the top of this file).
7. **No confirmation dialog on Save.** Catalogue edits aren't destructive and nothing is deleted, but turning off Published does take a record off the Users app. The editor says so above the form.

## Review fixes (Gate 2)

- **Android "Approximate" location no longer crashes.** With only coarse permission, `AndroidCurrentLocation` uses the network provider (GPS needs fine permission and threw `SecurityException`). Any platform error from the location button now shows a message instead of crashing.
- **A "new" record whose ID already existed is flagged.** The server's upsert merges into an existing document, so if someone else created the same ID after the list loaded, the save is shown as a warning (`ConfirmedSave.mergedIntoExisting`), not "Created".
- **Registration times are in IST** (see decision 4), not the server's UTC.
- **The editor reloads a record that arrives late** (e.g. after a create whose reload was slow), instead of keeping blank defaults.
- **A server refusal marks a field only until that field is edited.**
- Tests: `CatalogTest` now has 12 tests (IST display and payload; a create that merged into an existing record).

## Open questions

- Map picker: wanted, and with which provider (decision 1)?
- Should `isSample` be editable by organisers, or only owners? The server lets both set it.
- iOS: not built or run (no Mac). `IosCurrentLocation` and the `Info.plist` key need a check on a Mac.
