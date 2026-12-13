# URJA Organiser Architecture

## Project profile

| Decision | Project choice |
|---|---|
| UI | Shared Compose UI in `shared`; native platform shells |
| Targets | Android, iOS, and Desktop (JVM) |
| Backend | Shared Ktor client for Firebase callable Functions |
| Authentication | Firebase ID tokens supplied through the `FirebaseIdTokenProvider` platform boundary |
| Multi-tenant | No |
| Money | No; money-specific utilities are intentionally excluded |
| Consequential actions | Yes; match transitions, score/result publishing, announcements, stock and redemption changes, registration reviews, point adjustments and role grants require shared validation and server-confirmed outcomes |
| UI design | Screens are designed with the `ui-ux-pro-max` skill before they are built |
| Languages | English only, through shared i18n keys |
| Parity | Features target all enabled platforms; any deferral must be documented |
| Dependency injection | Manual composition; no DI framework |

This project follows the team's **KMP Architecture v2** guide (`kmp-arch-v2`, kept at
`C:\Users\anchi\Desktop\K Tech\KMP.md`); section numbers below refer to it. Where this profile and
the guide differ, this profile is the recorded decision.

Shared Compose UI is retained as the documented §13 variant of the architecture. Shared Ktor
callables are the documented transport choice so all three targets use one callable protocol;
platform authentication adapters provide ID tokens, and the backend remains the authorization
boundary. Firebase project ID and region are supplied through `FirebaseFunctionsConfig`, not
hard-coded into the repository.

## Module responsibilities

- `sharedLogic`: domain models, repository contracts, Ktor callable transport, configuration,
  localization, and shared tests. It has no platform SDK imports.
- `shared`: shared Compose screens and UI state; it depends on and exports `sharedLogic`.
- `androidApp`, `iosApp`, and `desktopApp`: app entry points and platform integration.

## Product specification

The product specification is **URJA Admin App — Specification** in
[`docs/specification.md`](docs/specification.md) (6 Dec 2026), a copy of the master at
`C:\Clients\URJA\documentation.md`. It replaces the earlier "URJA Organiser App" planning draft.
It defines:

- the data the app manages and its Firestore shapes, labelled as existing today or proposed
- roles and security
- the admin workflows
- what stays server-side
- the release phasing: R1 match operations, R2 schedule and content, R3 fest operations
- the list of backend gaps

Build each feature from a ticket that cites the relevant section of the specification. Proposed
callables and fields are not available until their backend tickets land in the URJA Users repo,
which owns `functions/` and `firestore.rules`.

Start match and live scores (ticket #7), finalising a result (ticket #8) and the roles and audit-log screen (ticket #18) are built. Notifications and streaming are not built yet; add them
with their approved feature work. No credentials or privileged tokens belong in the app.

## Sign-in (ticket #5)

All three platforms share one Firebase Auth path in `sharedLogic/auth`:

- `FirebaseRestAuth` calls the Firebase Auth REST API: `accounts:signInWithIdp` to exchange a
  Google ID token, and the secure-token endpoint to refresh. It works against the Auth emulator
  when `FirebaseFunctionsConfig.authEmulatorUrl` is set.
- `AuthRepository` owns the session and is the app's `FirebaseIdTokenProvider`. It forces a token
  refresh after sign-in and after a PERMISSION_DENIED callable response
  (`FirebaseCallableClient.onPermissionDenied`), and exposes `AuthState` to the UI.
- Roles: `resolveAdminRole` reads the `role` claim; `organizer: true` with no `role` means
  Organiser; no claim means access denied. `visibleSections`/`canAccess` decide what is shown.
  The Functions remain the authorization boundary.
- `AdminServices` is the manual composition root each shell builds once.

Each shell supplies only two platform pieces, injected at the entry point (no `expect`/`actual`):

| Platform | `GoogleIdTokenSource` | `SecureTokenStore` |
|---|---|---|
| Android | `CredentialManagerGoogleSignIn` (Credential Manager, Web client ID) | `KeystoreTokenStore` (AES-GCM key in Android Keystore) |
| iOS | `GoogleSignInBridge.swift` (GoogleSignIn SDK) via `BridgedGoogleIdTokenSource` | `KeychainTokenStore.swift` |
| Desktop | `LoopbackGoogleSignIn` (system browser, PKCE, `127.0.0.1` redirect) | `OsCredentialTokenStore` (OS credential store via java-keyring) |

Only the refresh token and last known claims are stored; the ID token lives in memory.
Firebase and OAuth settings come from `local.properties` (Android, Desktop) or
`iosApp/Configuration/Secrets.xcconfig` (iOS), none of which are committed; see
`local.properties.example`.

## Fixtures (ticket #6)

The Matches section lists server fixtures. Everything except the screen lives in
`sharedLogic/matches`:

- `CallableMatchRepository` calls `getMatches` through `FirebaseCallableClient` (built in
  `AdminServices.matches`) and maps the result with `parseMatches` into `AdminMatch`, where every
  field has a default. Failures become a typed `MatchLoadError` (not signed in, no permission,
  offline, malformed fixture on the server, not configured, unknown).
- `FixturesStore` holds the list for one signed-in user (created in `AuthGate`). A failed refresh
  keeps the last server-confirmed list and marks it stale with its update time; overlapping
  refreshes are dropped.
- `groupFixtures`, `matchesQuery`, `fixtureSports` and `visibleTo` group by day, put LIVE first,
  search, filter by sport, and limit scorers to their `scorerUids` once the server returns them.
- Times are shown in IST (`IstTime`): from `kickoffAt` when the response has it, otherwise the
  server's `startTimeLabel`. Switch to `getAdminMatches` when URJA-App#97 lands.

## Match actions (ticket #7)

Start match and live score updates go through `publishMatchUpdate`. Everything except the panel
lives in `sharedLogic/matches`:

- `ScoreRules.kt` is the one rule the screen and the use case share: `validateStart` and
  `validateScoreUpdate` return typed `StartBlockReason` / `ScoreBlockReason` values (score empty or
  over 32 characters after trimming, match not UPCOMING / not LIVE, role cannot update matches).
  Owner, Organiser and Scorer see the actions; the server still checks the `organizer` claim.
- `MatchUpdateRepository` (implemented by `CallableMatchRepository`, exposed as
  `AdminServices.matchUpdates`) sends `{ matchId, status: "LIVE" }` or
  `{ matchId, status: "LIVE", scoreA, scoreB }` and accepts only the answer
  `{ matchId, status: "LIVE" }`. Callable errors map to `MatchUpdateError`; an invalid transition
  or score shows the server's own message.
- `MatchUpdateStore` is the use case the scorer portal (#21) reuses. It validates first, sends one
  request at a time (a call made while one is in flight returns `Ignored`), reports success only
  after the server confirms, and keeps the last confirmed update visible, marked stale, after a
  failure. A confirmed update refreshes the fixture list.
- The server answers only `{ matchId, status }`, so the confirmed score is the exact value it
  accepted and the time is when this device received the confirmation. `withConfirmed` overlays a
  confirmed update on the fixture until a newer fixture list arrives.
- Not yet: the clock/detail field and the `notify` flag wait for URJA-App#98; until throttling
  ships the panel warns that every score update pushes to all users.

`MatchUpdateEmulatorTest` (jvmTest, opt-in) runs start, a refused second start, a score update
and the server's score limits against the Functions emulator; see its KDoc for the commands.

## Final result (ticket #8)

Finalising a LIVE match goes through `publishMatchUpdate({ matchId, status: "COMPLETED", scoreA,
scoreB, officialWinner, officialBonusAnswers })`. The server never lets the result change after this.

- `FinalResult.kt` (`sharedLogic/matches`) holds `FinalResultDraft` and `validateFinalResult`, which
  mirrors the server's own check:
  - the winner is `teamA` or `teamB`, by full name;
  - every bonus question has exactly one answer, taken from its options;
  - the scores follow the live score rule;
  - the match is LIVE and the role can update matches.
  `finalDraftFor` starts with the live scores and nothing chosen.
- `MatchUpdateStore.finaliseMatch` uses that rule before sending anything (`FinalBlocked`). It
  accepts only the answer `{ matchId, status: "COMPLETED" }`. `withConfirmed` then shows the
  completed match with its official winner and answers until the fixture list catches up.
- UI (`ui/matches/FinalResultSection.kt`): a LIVE match's panel has **Finalise result…**, which
  opens the form. It has radio groups with nothing preselected, and **Review result** stays
  disabled until the rule passes. The confirmation lists the scores, the winner and every answer,
  and says the result can't be changed. A completed match shows its result read only, with no
  edit action.
- Grading and points run on the server when the match completes (URJA-App#101).

## Roles and audit log (ticket #18)

The Roles section is owner only (`visibleSections`), and `AuthGate` builds a `RolesStore` only
for an owner. Everything except the screen lives in `sharedLogic/roles`:

- `RolesRepository` (implemented by `CallableRolesRepository`, exposed as `AdminServices.roles`)
  calls `listAdminUsers`, `setAdminRole` and `getAuditLog`. `listAdminUsers` comes from
  URJA-App#136. A `setAdminRole` answer for any role other than the one asked for is never
  treated as success.
- `RoleRules.kt` is the shared rule: email present and valid (the server's own check), reason up
  to 500 characters, owner only, and no self-demotion. It returns typed `RoleChangeBlockReason`s.
- `RolesStore` is the use case: one change at a time, success only after the server confirms, then
  it reloads the admin list and the first audit page. Failed loads keep the last list, marked stale.
- `AuditFilter` filters by person, action and IST date range. The server pages the log without
  filters, so the filter applies to the pages loaded so far; the screen says so.

Admin writes send a `platform` for the audit log. Each shell passes its `AdminPlatform` to `App`
(Android and Desktop by default from `desktop`, iOS explicitly in `MainViewController`).

Shared across admin features in `sharedLogic/data`: `AdminCallError` / `AdminCallException`
map callable failures to typed reasons (with the server's message and `details.field` when sent),
`callAdmin` wraps `FirebaseCallableClient`, and `JsonFields.kt` reads callable answers.

## Content section and catalogue (ticket #12)

The **Content** section (owner, organiser and coordinator; a coordinator sees only Events and Teams; fixtures moved to the Schedule section, #41). It lists `ContentPage`s from
`visibleContentPages(role)`: Sports, Events, Colleges, Teams and Venues for both roles, and Roles
(ticket #18) for owners only. Roles moved here from its own section so no role sees more than five
sections. Since the Schedule section (#41) an owner has six: the Desktop/tablet rail shows Schedule as
its own item, while the compact bottom bar (`bottomBarSections`) leaves it out to stay at five and
Matches shows a **Schedule** action there instead (`scheduleFromMatches`).

Everything except the screens lives in `sharedLogic/catalog`:

- `CatalogSchema` describes each kind's fields (type, required, ranges, patterns, links), mirroring
  the backend's `catalog.ts` parsers (URJA-App#96).
- `CatalogForm` is the shared rule set:
  - it edits every field as text;
  - it validates with typed `FieldBlockReason`s, including links to records that don't exist,
    min ≤ max team size, and registration closing after it opens;
  - it builds the payload: all values for a new record, only changed fields for an edit, `null`
    to clear an optional link or URL.
- `CatalogRepository` (`CallableCatalogRepository`, exposed as `AdminServices.catalog`) calls
  `listCatalog` and the five `upsert*` callables. It accepts only an answer for the same ID.
- `CatalogStore`:
  - one save at a time, confirmed by the server, then a reload;
  - a failed load keeps the list, marked stale;
  - an `invalid-argument` refusal keeps the server's `details.field`, so the form marks that field.

"Use my current location" for venues comes through `CurrentLocationSource`, passed to `App`:

- `AndroidCurrentLocation` (androidApp, `LocationManager`, permission at the point of use);
- `IosCurrentLocation` (shared/iosMain, `CLLocationManager`);
- none on Desktop.

There is no map picker yet.

## Sport scoring setup (ticket #19)

Content → **Scoring** (owner and organiser; not coordinators) sets each sport's counters, score buttons and score
text. Everything except the screen lives in `sharedLogic/scoring`:

- `ScoringDefinition` (counters, buttons, `scoreTemplate`) with JSON to and from
  `sports/{sportId}.scoring` (backend URJA-App#114).
- `ScoringRules.validate` returns `ScoringProblem`s whose `ScoringBlockReason` names match the
  server's `details.reason`, with the same limits.
- `ScoringEngine` (`start`, `press`, `undo`, `render`) is the scoreboard the scorer portal (#21)
  will use. Counters never go below 0, and Undo replays the history from the starting counters.
- No presets (#43): a sport starts blank (`ScoringStarts.startFor`: saved definition, else blank);
  the owner sets its buttons. `EffectText` reads effects typed as `runs+6, balls+1`.

`CatalogStore.saveScoring` sends `{ id, scoring }` through `upsertSport`, so no other sport field
changes. A `SPORT_LIVE` refusal is shown with its own message. `AdminCallException.serverReason`
now carries the server's `details.reason`.

## Sports coordinators (tickets #20, #40)

The owner makes **sports coordinators** per sport (URJA-App#156); coordinators pick each match's
organisers. The `scorer` role (wire value unchanged) shows as **Match organiser**, and the all-sports
`organiser` role is retired from the Roles page (accounts that still carry it keep working).

- **Role and token:** `AdminRole.COORDINATOR("coordinator")`, "Sports coordinator". `AdminClaims.sportIds`
  reaches `UserSession.assignedSportIds`.
- **Visibility (`navigation/Section.kt`):** a coordinator sees Matches, Schedule and Content, and in Content only
  Events and Teams (`listCatalog` accepts coordinators; the server answers
  `SPORT_NOT_COORDINATED` for other sports). `ContentPage.COORDINATORS` and `ROLES` are owner only.
- **What a coordinator sees in Matches:** like a match organiser, `visibleTo` and `sportsScorableBy`
  limit them to their assigned sports.
- **Pending first sign-in:** a token without a role makes `AuthRepository` call `getMyAdminProfile`
  (`PendingAccessCheck`), which applies a pending assignment and refreshes the token.
- **Refusals:** `MatchUpdateError.SPORT_NOT_ASSIGNED` and `NO_SPORT` map the server's `details.reason`.
- **Content -> Sports coordinators** (`ui/content/CoordinatorsScreen.kt`, owner only): each sport with
  its coordinators, assign by email, remove behind a confirmation.
  - `sharedLogic/coordinators` holds `CoordinatorsRepository` (`listCoordinators`,
    `assignSportCoordinator({sportId, email, assign, platform})` -> `{uid, email, role, sportIds,
    pending, changed}`), `validateAssignment`, `coordinatorsOf`, `matchesSearch` and
    `CoordinatorsStore`: one change at a time, confirmed by the server, then a reload.
- **Editing (#43):** `CatalogState.mayEdit(session, kind, id)` (`matches/FixtureFilter.kt`) says whether a
  coordinator may edit a record (their sports' events and teams only); `CatalogScreen` uses it to decide
  whether to open a record straight into the editor. The server still checks every write.
- **Roles page:** offers `grantableRoles` (Owner, Desk, Viewer), what `setAdminRole` grants.

## Scorer portal (ticket #21)

When a match's sport has score buttons, opening the match shows the scoreboard (`ScoreboardPanel`,
a side pane or a bottom sheet) instead of #7's free-text score form.

- **Definitions:** `ScoringDefinitionsStore` loads them through `getScoringDefinitions`
  (URJA-App#141), which returns a match organiser's or sports coordinator's own sports, or every sport for owners and
  organisers. A loaded set is kept for the session; a failed load is retried whenever a match is
  opened. While loading or failed, the match shows `ButtonsUnavailable` (with Retry), never #7's
  free-text form, so a network drop can't quietly swap the scorer's buttons for a text box.
- **Choosing the definition:** `scoringFor(match, sports)` picks it by `sportId` only, never by the
  sport's name (two sports can share one).
- **The queue:** `ScorerBoardStore` (`sharedLogic/scoring`) applies each tap with `ScoringEngine` at
  once and queues the resulting absolute scores. They are sent in order through
  `publishLiveScore`, one at a time, so a retry can't double-count.
  - A failure stops the queue and marks the last confirmed score stale; Retry resumes.
  - Undo drops a tap that was never sent. Once a tap has been sent, even if that send failed (it
    may still have reached the server), Undo queues a correction instead.
  - A live match resumes from its current score by parsing it with the template
    (`ScoringEngine.parse`), and shows that score as the last confirmed one. If the score can't be
    read, taps wait until the scorer chooses to count from 0.
  - Closing with scores still waiting to send asks first; swiping the sheet away is blocked then.
- **Desktop keys:** a button's shortcut scores for the first team, and Shift+key for the second.
  Keys are matched by physical key (`shortcutOf(event.key)`), not by the typed character, because
  Shift+6 types "^" on most keyboards.
- **Pushes:** score updates don't push; since URJA-App#98, `publishMatchUpdate` pushes a score only
  when asked (`notify: true`), and the app never asks. Only Start match notifies everyone.

## Fest settings and content (ticket #14)

`CatalogKind` also covers the seven content collections from URJA-App#106: fest settings, era
cards, heritage sports, legends, past editions, UDAAN milestones and future champions.

- **Flags on each kind:** `isContent`, `factChecked` and `fixedIds` (`current`, or the four eras).
- **Same editor as the catalogue:** each kind has its own Content page and uses #12's
  schema-driven editor.
- **New field types:** `DAYS` (`1 | 2027-02-18 | AADI` per line) and `KEY_MOMENTS`
  (`label | iconKey`). Dotted fields (`minAppVersion.android`) fold into one object, as
  `eligibility.*` does.
- **Loading:** `CatalogStore.refresh` loads `listContent` after `listCatalog`. A content failure is
  kept in `contentLoadError` and doesn't block the catalogue.
- **Fact check:** `CatalogStore.factCheck` calls `factCheckContent` with the record's
  `contentVersion` from `listContent`, so a check approves the version the checker read. The editor
  shows each record's fact-check state; anyone other than the last content editor gets **Mark as
  fact-checked**, disabled while the form has unsaved edits. An unedited form follows a reload to
  the newer version. The server's `NOT_FACT_CHECKED`, `SAME_PERSON` and `STALE` refusals have their
  own messages; a `STALE` refusal reloads.
- **Mirrored rules:** fest days are real dates, numbered 1, 2, 3… on consecutive IST days inside the
  fest window; a past edition's `year` equals its ID; hero venue/kickoff text only without a match.
- **Sample-content check** (`ContentPage.SAMPLE_CHECK`, spec §6.1 step 8): `CatalogState.sampleCheck()`
  lists every loaded catalogue and content record with `isSample: true`, by collection. It is
  `clear` only when every collection loaded and none is left. It relies on the `isSample` flag (the
  seeds set it), not ID prefixes, which real records share (`ev_`, `v_`). Matches and goodies
  aren't covered yet.

## Schedule (tickets #11 and #41)

The **Schedule** section (`Section.SCHEDULE`, after Matches; owner, organiser and coordinator)
replaced Content → Fixtures. A coordinator sees and schedules only their sports; the owner sees all.
It lists every fixture of those sports, drafts included, grouped by IST day, and creates, edits,
publishes and imports upcoming fixtures. The Matches section is unchanged.

- **Loading:** `CallableMatchRepository` calls `getAdminMatches` (URJA-App#97). `AdminMatch` also
  carries `eventId`, `teamAId`, `teamBId`, `durationMinutes` and `isSample`.
- **Shared logic** in `sharedLogic/fixtures`:
  - `FixtureDraft`: kick-off is an IST `date` and `time`; `kickoffIso`, `kickoffLabel`, the date and
    time picker helpers (`pickerMillis`, `withPickedMillis`, `withTime`) all go through `IstTime`
    (never a hard-coded offset, never the device zone), so composables don't format or parse dates;
  - `FixtureRules`: typed `FixtureBlockReason`s mirroring `upsertFixture`, payload of changed fields,
    top-performer options, a generated ID for new fixtures (`newId`, from the stage), the fest day
    of an existing fixture on the same date (`dayNumberOn`), and `formField`, which maps a server
    `details.field` (`kickoffAt`, `venueId`, ...) to the form field that shows it;
  - `scheduleView(session, matches, catalog, sport)`: the days, catalogue and sport chips for one
    session (coordinators narrowed by `visibleTo`), plus `FixtureDay.heading()`;
  - `FixtureEditState.fieldError` / `bannerError`: a refusal appears under the field the server
    names, or in a banner when it names none; `canCommitImport`;
  - `FixtureCsv`, `FixtureRepository` and `FixtureEditStore`. `AuthGate` builds the store with the
    device's `AdminPlatform`, so iOS writes are recorded as iOS.
- **Saves:** `save` returns a `FixtureSaveOutcome`; the form moves on only when `saved` is set (the
  server confirmed it). Opening a form calls `clearOutcome`, so no other fixture's notice shows.
- **Import safety:** the dry run's result is stored with the rows it checked (`dryRunRows`).
  `commitImport` sends exactly those rows, and only when they're still the rows read; the screen
  enables the commit button only when `canCommitImport`, then asks for confirmation
  (`ConfirmationDialog`). A request in flight blocks a new check. The server checks every row again
  when committing.
- **Import file (Desktop):** `ScheduleScreen` takes `pickCsv: (suspend () -> String?)?`, passed down
  from `App`. The Desktop app implements it with `java.awt.FileDialog` (no new dependency and no
  `expect`/`actual`); pasting CSV stays as the fallback.
- **Deferral (phones):** on Android and iOS CSV import is not offered (the screen says so); phones
  view and edit single matches. Revisit with a platform file picker when phone import is needed.
- **UI:** `ui/schedule/ScheduleScreen.kt` (list and layout), `ScheduleForm.kt`, `ScheduleImport.kt`.
  List pane left (`schedulePaneWidth`) and form pane right on wide windows; on narrower windows the
  list and the form are separate full screens. Form state (`FixtureDraft.encode`/`decode`) and the
  open view are saveable, so they survive rotation and process death.
- **Server refusals:** `VENUE_CLASH`, `TEAM_CLASH`, `NOT_UPCOMING`, `HAS_PREDICTIONS` and
  `SPORT_NOT_COORDINATED` have their own messages (`FixtureBlockReason.fromServer`).
- Coordinators are per sport (#40) and organisers per match (#42), so fixtures have no scorer field;
  spec §6.2's "scorer assigned" check is superseded.

## Check-in sites (ticket #13)

A Content page, **Check-in sites**, for owners and organisers. It sets each sport's point, radius
and minimum stay in `checkInSites/{sportId}` (the URJA-App#85 format).
- `sharedLogic/checkin/CheckInSites.kt`:
  - `validateSite` is the shared rule for the #85 ranges (lat ±90, lng ±180, radius 25–2000 m,
    stay 0–480 min, whole numbers);
  - `venueOptions` and `venuesForSport` come from the catalogue;
  - `CallableCheckInSitesRepository` calls `listCheckInSites` / `upsertCheckInSite`
    (URJA-App#103);
  - `CheckInSitesStore`: one save at a time; success only from the server. A new attempt clears
    the last confirmation, and a failure is tied to its sport (`saveErrorSportId`);
  - `SiteDraft.NEW` holds the new-site defaults (`CheckInRanges.DEFAULT_*`: 150 m, 20 min).
- UI (`ui/content/CheckInSitesScreen.kt`): one card per sport.
  - The status: not set, a summary, or sample.
  - A warning when the sport's events use more than one venue.
  - Coordinates are typed, copied from a venue, or taken from **Use my current location**
    (Android/iOS, via `CurrentLocationSource`).
  - Radius and stay fields, with the note that a stay change affects new check-ins only.
  - A card drops its typed values only when `save` returns `Saved`; unsaved values survive
    rotation and process death.
  - There's no in-app map: **Open the point in Maps** shows the centre, and the radius is stated
    in words.

## Match announcements (ticket #9)

`sharedLogic/announcements/MatchAnnouncement.kt` holds the flow; the server (URJA-App#108) writes
the copy and sends the push.
- `CallableMatchAnnouncementRepository` makes three calls:
  1. `previewMatchAnnouncement({ matchId })` returns the server's title and body.
  2. `saveAnnouncement` saves that copy **unchanged** as a `MATCH` draft for everyone.
  3. `sendAnnouncement({ id })` returns `delivered`, `failed` and `alreadySent`.
  Calls go through `callAdmin`; failures map from `AdminCallException` to `AnnouncementError`.
  `NO_VENUE_LOCATION` and `NO_KICKOFF` come from the server's `details.reason`, and a bare HTTP 404
  means the callables aren't deployed. Writes send `AdminPlatform.wireValue`.
- `MatchAnnouncementStore` (one per session, built in `AuthGate` for owners and organisers):
  - handles one request at a time;
  - keeps each match's draft id until the server confirms the send, even when the dialog closes,
    so a retry or a reopen re-sends the same announcement, which the server delivers at most once.
    If the copy changed it updates that draft; if the server says it already went out (`SENT`),
    sending again only returns the earlier counts (`alreadySent`);
  - notes when a match was already announced this session;
  - shows success only from the server's answer.
  The kept ids live for the session only: a process death in the seconds after an unconfirmed send
  loses them.
- UI: owners and organisers see **Announce match…** on an upcoming or live match's panel. The
  `AnnouncementDialog` shows the preview read-only, then **Send announcement**, then an explicit
  **Yes, send it now**, then the server's counts.
- The store reaches the panel as a parameter: `AuthGate` → `AppShell` → `MatchesScreen` →
  `MatchPanelHost`, like the other stores.
## Leaderboard (ticket #10)

The Leaderboard section shows `getLeaderboards` (URJA-App#101) as the server returns it.
- `sharedLogic/leaderboard/Leaderboards.kt` has `parseLeaderboards`, `CallableLeaderboardRepository`
  (through `callAdmin`) and `LeaderboardStore`.
  - `parseLeaderboards` reads only `totalPoints`, which is **leaderboard points** (prediction
    points). A wallet balance is never read, shown or used for ranking. A college id is never
    shown in place of a college's name.
  - Athletes with equal points share a rank (1, 1, 3). `Leaderboards.leaders` is everyone at the
    top rank, so a tie shows **Joint leaders** instead of picking one.
  - `LeaderboardStore` is built once per session in `AuthGate` for the roles that see the
    section. It loads when the section first opens, refreshes on demand, and keeps the last
    boards, marked stale, after a failure. Errors use the load wording (`loadMessageKey`); a
    server without the callable says leaderboards aren't available yet.
- `ui/leaderboard/LeaderboardScreen.kt` shows the leader card, then the top 10 athletes and top 10
  colleges, with **Refresh**. Rows are keyed by position, because tied athletes can share a rank
  and a name.

## Required practices

- Keep business decisions, validation, projections, and user-facing strings in `sharedLogic`.
- Keep platform services behind shared repository interfaces and inject them manually.
- Use typed shared blocking reasons for refusable actions; UI and use cases must use the same
  rule, and failed callable requests must never appear successful.
- Preserve `CancellationException`; annotate public throwing suspend APIs with `@Throws`.
- Do not add platform `expect`/`actual` implementations or direct Firestore writes for
  authoritative match data.
- Build and test Android, Desktop, and iOS for shared changes. iOS builds require macOS/Xcode.
- Design every new screen with the `ui-ux-pro-max` skill. Keep its design tokens and components
  in `shared` so screens never hard-code styling values (KMP Architecture v2 §13).
