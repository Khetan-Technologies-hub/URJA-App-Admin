# URJA Admin App — Specification

**What this is:** the specification for **URJA Admin**, the organisers' app for publishing and running URJA 2027. With it, the **URJA Users app** can run on real fest data instead of the demo data it ships today.

**Platforms:** URJA Admin is a **Kotlin Multiplatform + Compose Multiplatform app for Android, iOS and Desktop (JVM)**. It is **not a web portal**. Its code lives in `C:\Clients\URJA\URJA Admin`. That repo's `ARCHITECTURE.md` sets the ground rules:
- shared Compose UI in `shared`; domain, validation and transport in `sharedLogic`
- Firebase **callable Functions reached through a shared Ktor client**
- Firebase ID tokens supplied through a `FirebaseIdTokenProvider` platform boundary
- manual dependency injection
- no direct Firestore writes for authoritative match data

**Who it is for:** the Product Owner and Manager, who scope it, and the developers who build URJA Admin, the Firebase Functions behind it, and the Users-app changes that read its data.

**Source of truth:** this was written against the Users repo's `main` branch at commit `e6900db` (6 Dec 2026). Every "exists today" statement was checked against that code, not against ticket status or older READMEs. `main` was intentionally rolled back on 5 Dec 2026, so several closed tickets (#50, #53, #54, #55) and parts of `functions/README.md` describe work that is **not** in the code. See [§2.4](#24-known-documentation-drift).

**Replaces:** the 5 Dec 2026 planning draft "URJA Organiser App" that lived at this same path. [§13](#13-changes-from-the-5-dec-organiser-app-draft) lists what carried over and what was corrected.

### Status labels used throughout

| Label | Meaning |
|---|---|
| **✅ EXISTS** | In the code on `main` today (app, Functions or `firestore.rules`). |
| **🟡 PARTIAL** | Something exists, but it is demo-only, client-side only, or missing pieces the admin app needs. |
| **🆕 PROPOSED** | Doesn't exist. This spec proposes it. Field names are proposals and can change at ticket time. |
| **📌 DECIDED** | Agreed in a ticket doc (for example #85) but not built yet. |

---

## Table of contents

1. [Purpose, scope and release phasing](#1-purpose-scope-and-release-phasing)
2. [How the Users app gets its data today](#2-how-the-users-app-gets-its-data-today)
   - 2.1 [Repositories](#21-repositories)
   - 2.2 [Firestore collections in use](#22-firestore-collections-in-use)
   - 2.3 [Cloud Functions on main](#23-cloud-functions-on-main)
   - 2.4 [Known documentation drift](#24-known-documentation-drift)
3. [Design principles](#3-design-principles)
4. [Roles, authentication and security](#4-roles-authentication-and-security)
5. [Data the admin app manages](#5-data-the-admin-app-manages)
   - 5.1 [Fest settings and edition](#51-fest-settings-and-edition)
   - 5.2 [Eras and era content](#52-eras-and-era-content)
   - 5.3 [Heritage sports (AADI / VIRASAT)](#53-heritage-sports-aadi--virasat)
   - 5.4 [Legends](#54-legends)
   - 5.5 [Past editions, milestones, future champions](#55-past-editions-milestones-future-champions)
   - 5.6 [Colleges and teams](#56-colleges-and-teams)
   - 5.7 [Sports and events](#57-sports-and-events)
   - 5.8 [Venues and check-in geofences](#58-venues-and-check-in-geofences)
   - 5.9 [Matches and fixtures](#59-matches-and-fixtures)
   - 5.10 [Live score feed](#510-live-score-feed)
   - 5.11 [Prediction settings and lock rules](#511-prediction-settings-and-lock-rules)
   - 5.12 [Points configuration, tiers and ranks](#512-points-configuration-tiers-and-ranks)
   - 5.13 [Goodies, stock and redemptions](#513-goodies-stock-and-redemptions)
   - 5.14 [Notifications and announcements](#514-notifications-and-announcements)
   - 5.15 [Live streams](#515-live-streams)
   - 5.16 [Users and profiles](#516-users-and-profiles)
   - 5.17 [Event registrations](#517-event-registrations)
   - 5.18 [Venue check-ins](#518-venue-check-ins)
   - 5.19 [Points ledger, accounts and leaderboards](#519-points-ledger-accounts-and-leaderboards)
   - 5.20 [Audit log](#520-audit-log)
6. [Admin workflows](#6-admin-workflows)
7. [Server-side vs admin-app responsibilities](#7-server-side-vs-admin-app-responsibilities)
8. [Firestore rules changes](#8-firestore-rules-changes)
9. [Users-app changes needed to consume admin data](#9-users-app-changes-needed-to-consume-admin-data)
10. [Gaps: needs a backend/admin source](#10-gaps-needs-a-backendadmin-source)
11. [Open questions for the Product Owner](#11-open-questions-for-the-product-owner)
12. [Appendix: enums, formats and ID conventions](#12-appendix-enums-formats-and-id-conventions)
13. [Changes from the 5 Dec Organiser App draft](#13-changes-from-the-5-dec-organiser-app-draft)

---

## 1. Purpose, scope and release phasing

All sports, teams, colleges, matches, venues, goodies, leaderboards and most era content in the Users app today are **sample data**, hard-coded in `DemoUrjaRepository.kt`, `UrjaAppStore.kt`, `FestShowcase.kt` and a few screens. The organisers will publish the real data through URJA Admin.

**In scope:**
- Publishing and editing reference content: sports, events, colleges, teams, venues, era content, legends and goodies.
- Publishing the schedule, running live matches and finalising results.
- Configuring predictions, points, check-in geofences and stock.
- Running fest-day operations: redemption desk, registration approvals, check-in oversight, announcements.
- Read-only views of users, ledgers and leaderboards, plus audited manual corrections.

**Out of scope here:** URJA Admin's visual design (no organiser mockup exists yet) and the Users-app UI. [§9](#9-users-app-changes-needed-to-consume-admin-data) lists the Users-app changes needed, but each is its own ticket in the Users repo.

**Proposed phasing 🆕.** The 5 Dec draft limited the first release to match operations. This spec keeps that order and adds the rest as later releases. Every phase targets Android, iOS and Desktop, per the Admin repo's parity rule.

| Release | Contents | Depends on (backend) |
|---|---|---|
| **R1: Match operations** | Sign-in + role gate, fixture list, start match, live scores (+ clock text), finalise result, match announcement, points-leader view | ✅ `getMatches`, `publishMatchUpdate`; 🆕 clock-text extension, `sendAnnouncement`, leaderboards |
| **R2: Schedule and content** | Fixtures create/edit/import, sports, events, colleges, teams, venues, check-in sites, era content, legends, fest config, points config | 🆕 admin CRUD callables, `upsertFixture` |
| **R3: Fest operations** | Redemption desk, stock, registrations review, check-in dashboards, user lookup, point adjustments, audit view, role management | 🆕 redemption, registration, check-in (📌 #85) and admin callables |

---

## 2. How the Users app gets its data today

### 2.1 Repositories

Paths are relative to `shared/src/commonMain/kotlin/com/khetantechnologies/urja/` in the Users repo.

| Contract (`data/Repositories.kt`) | Methods | Implementation on `main` | Status |
|---|---|---|---|
| `AuthRepository` | `signInWithGoogle`, `restoreSession`, `signOut`, `participatingColleges`, `sportsInterests` | `FirebaseUrjaRepository`: Firebase Auth (Google) + `users/{uid}`. **Both lists are hard-coded** in `DemoUrjaRepository`. | 🟡 |
| `CatalogRepository` | `getAadiOriginSports`, `getVirasatTraditionalSports`, `getLegends`, `getPastEditions`, `getUdaanMilestones`, `getVijayFutureChampions`, `getEvents`, `getVenues` (+ `…ById`) | **Demo only.** `FirebaseUrjaRepository extends DemoUrjaRepository` and does not override any of these. | 🟡 demo |
| `MatchRepository` | `getInitialMatches`, `simulateLiveScoreTick` | **Demo only.** The app never calls `getMatches` and never reads `liveMatchFeed`. | 🟡 demo |
| `PredictionGrader` | `canPredict`, `gradePrediction` | `DefaultPredictionGrader`: pure client-side rules | 🟡 client-side |
| `EngagementCatalogRepository` | `getGoodies`, `getSeedLeaderboard` | **Demo only** (6 goodies, 7 fake leaderboard rows) | 🟡 demo |
| `UserStateRepository` | `loadUserState`, `saveUserState` | `userStates/{uid}`: a single JSON blob written by the client | 🟡 untrusted |
| `ProfileRepository` | `saveProfile` | `users/{uid}`: structured fields | ✅ |

`UrjaAppStore.loadInitialData()` loads every list **once** at start-up. There is no live listener, so anything URJA Admin publishes won't reach an open Users app until it restarts ([§9](#9-users-app-changes-needed-to-consume-admin-data)).

The store also **seeds every user** with demo registrations, predictions, check-ins, a voucher and ledger entries. A Firebase user with no saved state is reset to empty, but a demo user keeps them. Points, grading, check-in verification, registration bonuses and redemption are all computed **in the Users app** today.

### 2.2 Firestore collections in use

| Path | Read by | Written by | Rule on `main` | Status |
|---|---|---|---|---|
| `users/{uid}` | Owner (Users app) | Owner (Users app) | owner read/write | ✅ |
| `users/{uid}/notificationDevices/{deviceId}` | Functions (collection group) | Owner (Users app) | owner create/update with schema check; no client reads | ✅ |
| `users/{uid}/state/main` | Users app (legacy migration only) | none now | denied by catch-all | legacy |
| `userStates/{uid}` | Owner | Owner | owner read/write; "never trusted for balances" | ✅ (untrusted) |
| `matches/{matchId}` | Functions | Functions (`publishMatchUpdate`) | **no client access** | ✅ |
| `liveMatchFeed/{matchId}` | Any signed-in user (Users app does not read it yet) | Functions | signed-in read, no writes | ✅ |
| `notificationDeliveries/{eventId}` | Functions | Functions | denied (catch-all) | ✅ |
| `predictions/{uid}/matches/{matchId}` | Owner | nothing on `main` | owner read, no writes | 🟡 rule only |
| `pointLedgers/{uid}/transactions/{txId}` | Owner | nothing on `main` | owner read, no writes | 🟡 rule only |
| `pointsAccounts/{uid}` | nobody | nothing on `main` | denied | 🟡 rule only |
| everything else | n/a | n/a | `allow read, write: if false` | n/a |

### 2.3 Cloud Functions on main

`functions/src/index.ts` exports exactly four functions:

| Function | Type | Purpose | Auth |
|---|---|---|---|
| `getMatches` | callable | Returns every `matches/*` document, ordered by document ID. Result fields (`officialWinner`, `officialAnswer`, `officialBonusAnswers`) are hidden until `COMPLETED`. | any signed-in user |
| `publishMatchUpdate` | callable | `UPCOMING → LIVE`, live score update (`LIVE → LIVE` with both scores), `LIVE → COMPLETED` with result. Transactional. Mirrors changes to `liveMatchFeed`. | custom claim **`organizer: true`** |
| `deliverMatchNotifications` | Firestore trigger on `matches/{matchId}` update | Push on start, on every live score change, and on final result | n/a |
| `remindUpcomingMatches` | scheduled, every minute | "Starts in 15 minutes" push for `UPCOMING` matches whose `kickoffAt` is 14–15 min away | n/a |

There is **no** callable on `main` to create or edit a fixture, read leaderboards, or send an announcement. Fixtures can only be created with the Admin SDK or the Firebase console.

### 2.4 Known documentation drift

- `functions/README.md` still documents `savePrediction`, `getMyPredictions`, `gradePredictionsOnResult`, `getMyPointLedger`, `awardWelcomeBonus`, `registerTeamForEvent`, `submitVenueCheckIn`, `getRewardsData`, `redeemGoodie`, `goodies/{id}`, `voucherCodes/{code}` and `venueGeofences/{venueId}`. **None of these exist on `main`.** They were removed in the 5 Dec rollback. Unmerged branches (`e4.9a-server-predictions`, `e4.9b-server-grading-points`, `e4.9c-server-redemption`) hold that code as prior art only. Ticket #85 already asks to remove the stale README sections.
- `getLeaderboards` (mentioned in the 5 Dec draft) **does not exist on `main`**.
- `liveMatchFeed` and live score updates, described as "planned in #61" in the 5 Dec draft, **do exist on `main`** now.
- The check-in geofence design changed: the stale README says `venueGeofences/{venueId}` (per venue, with photo). Ticket #85 (📌 decided 6 Dec 2026) says `checkInSites/{sportId}` (per sport, GPS only, two-step with a minimum stay). **This spec follows #85.**
- The Users repo's `CLAUDE.md`/`README.md` list screen files (`AadiTabScreen.kt` and others) that no longer exist. The current screens are `HomeScreen`, `ScheduleScreen`, `LiveScreen`, `RewardsScreen`, `ProfileScreen` and the detail screens.

---

## 3. Design principles

1. **The server is the authority for anything that awards points, spends points or changes match state.** URJA Admin calls trusted Cloud Functions for these and never writes those documents directly. This matches `firestore.rules`, which deny client writes to `matches`, `predictions`, `pointLedgers` and `pointsAccounts`.
2. **All admin writes go through admin callables**, reference content included. URJA Admin's architecture already uses the shared Ktor callable transport and forbids direct Firestore writes for match data. One rule for everything keeps the three platforms identical, puts validation in one place (shared with seed scripts), and lets every write be audited. Firestore rules stay closed to client writes ([§8](#8-firestore-rules-changes)).
3. **Server-confirmed outcomes only.** The app shows what the callable returned, never an optimistic success ([§6.10](#610-operational-ux-rules-all-platforms)).
4. **Stable IDs.** IDs are lowercase slugs (`[a-z0-9_-]{1,128}`, the same limit as `publishMatchUpdate`'s `matchId` check) and never change once published. Predictions, check-ins, ledgers and notification deep links key on them.
5. **Store facts, derive labels.** Store timestamps (`kickoffAt`) and numbers (`lat`/`lng`). Derive the display strings the Users app reads today (`dayLabel`, `startTimeLabel`, `countdownLabel`, `coordinatesLabel`) on the server ([§12](#12-appendix-enums-formats-and-id-conventions)).
6. **All times are IST (Asia/Kolkata)**, never the device's timezone. That matters on a Desktop or phone set to another zone. Store Firestore `Timestamp` (UTC). The daily check-in limit uses the IST calendar day (#85).
7. **Every document carries `isSample: boolean`** so sample content can't ship (PRD non-negotiable 4, backlog E5.1).
8. **Every admin write is audited** ([§5.20](#520-audit-log)).
9. **No secrets in any app build.** Service-account keys, APNs keys and stream ingest keys stay in Functions configuration or Secret Manager. Firebase project ID and region come from `FirebaseFunctionsConfig` (Admin `ARCHITECTURE.md`), not hard-coded.

---

## 4. Roles, authentication and security

### 4.1 What exists today ✅

- The only organiser check is in `publishMatchUpdate`: `request.auth.token.organizer === true` (`toHandlerRequest` in `functions/src/matches.ts`). Roles and user IDs come from the verified callable context, never from request data.
- No admin claim is referenced in `firestore.rules`.
- No admin callables, no way to grant claims, and no audit log.
- URJA Admin has a KMP scaffold (`androidApp`, `iosApp`, `desktopApp`, `shared`, `sharedLogic`), but sign-in and features aren't built yet.

### 4.2 Proposed roles 🆕

Keep the existing boolean `organizer` claim so `publishMatchUpdate` keeps working unchanged, and add a `role` claim:

| Role (`role` claim) | Also sets | Can do |
|---|---|---|
| `owner` | `organizer: true` | Everything, including granting roles, editing points config, amending results, and manual point adjustments |
| `organiser` | `organizer: true` | Publish and edit content, fixtures, venues, geofences, goodies and stock; run matches; approve registrations; send announcements |
| `scorer` | `organizer: true`* | Only start a match, update scores and clock text, and finalise results, for assigned matches (`matches.scorerUids` 🆕) |
| `desk` | none | Look up and mark vouchers collected; read-only stock |
| `viewer` | none | Read-only dashboards |

\* Until `publishMatchUpdate` checks `scorerUids`, a scorer is effectively a full organiser for match updates. Proposed: if `role == "scorer"`, require `auth.uid in match.scorerUids`.

The app shows only the screens a role allows. A signed-in account with no role sees an access-denied state and never calls admin operations. **The Functions are the real boundary:** hiding a button is not access control.

### 4.3 Granting roles 🆕

- Use a callable `setAdminRole({ email, role | null })`, `owner` only. It sets custom claims with the Admin SDK and writes an audit entry. The first owner is bootstrapped once by the Manager with an Admin SDK script.
- Keep an allow-list in `adminUsers/{uid}`: `email`, `role`, `grantedBy`, `grantedAt`, `active`. Claims refresh on the next ID-token refresh, so the app forces a token refresh through `FirebaseIdTokenProvider` after sign-in and after a 403.
- An admin can also be an athlete in the Users app. Claims don't change Users-app behaviour.

### 4.4 App security requirements 🆕

- **Sign-in:** Firebase Auth with Google on all three platforms.
  - Android and iOS use the platform Google sign-in SDKs, as the Users app does.
  - **Desktop (JVM) has no Firebase Auth SDK.** Use the OAuth 2.0 loopback / system-browser flow, exchange the Google ID token with the Firebase Auth REST API (`signInWithIdp`), and refresh the token with the secure-token REST endpoint. This sits behind `FirebaseIdTokenProvider`.
- **Token storage:** Android Keystore-backed storage, iOS Keychain, Desktop OS credential store (Windows Credential Manager / macOS Keychain). Never plain files.
- **App Check:** Play Integrity (Android) and App Attest (iOS) on admin callables. Desktop has no App Check attestation provider, so Desktop admin calls rely on role claims, short-lived tokens and the audit log. Decide whether to require App Check for Android/iOS only, or to use debug tokens on Desktop ([§11](#11-open-questions-for-the-product-owner) Q13).
- **MFA:** required on `owner`/`organiser` Google accounts (organisational policy).
- **PII:** show the least needed. Phone and roll numbers are visible only to `owner`/`organiser`; exports are audited.
- **Distribution:** Android and iOS internal or enterprise builds (not public store listings, unless the PO decides otherwise); Desktop installers per the OS choice in [§11](#11-open-questions-for-the-product-owner) Q14.

---

## 5. Data the admin app manages

Each entity lists: **what the Users app reads today** (Kotlin model and source), **the Firestore shape** (existing or proposed), **validation**, **who writes** (always through a callable, [§3](#3-design-principles)), and the **Users-app change** needed.

Common fields on every admin-managed document 🆕:

| Field | Type | Notes |
|---|---|---|
| `isSample` | bool | `true` for seeded and demo data. Release blocker if any remain. |
| `published` | bool | Drafts stay `false` and are never served to the Users app. |
| `sortOrder` | int | Display order. Today the order is the demo list order. |
| `createdAt`, `updatedAt` | Timestamp | Server timestamps |
| `updatedBy` | string (uid) | Set by the callable from auth context |

Validation lives in two places: the Functions are authoritative, and `sharedLogic` mirrors the same rules as typed blocking reasons, so the UI can explain a refusal before sending (Admin `ARCHITECTURE.md`).

### 5.1 Fest settings and edition

**Today 🟡 hard-coded in the Users app:**
- `FestShowcase.edition = "11TH EDITION • TIET"`
- Fest countdown in `HomeScreen.kt`: `baseStart = 1802953800000` (18 Feb 2027 18:00 IST) to `baseEnd = 1803320999000` (22 Feb 2027 23:59:59 IST)
- Day → era mapping in `FestShowcase.eraForDay(dayNumber)`: 1 → AADI, 2 → VIRASAT, 3 → UDAAN, 4+ → VIJAY

**Proposed 🆕 `festConfig/current`:**

| Field | Type | Validation |
|---|---|---|
| `editionLabel` | string | 1–40 chars |
| `hostInstitution` | string | |
| `festStartAt`, `festEndAt` | Timestamp | start < end |
| `timezone` | string | `Asia/Kolkata` |
| `days` | `{ dayNumber:int≥1, date:"YYYY-MM-DD", era:"AADI"\|"VIRASAT"\|"UDAAN"\|"VIJAY" }[]` | contiguous from 1; inside the fest window |
| `minAppVersion` | `{ android, ios }` | optional force-update gate for the Users app |

**Who writes:** `owner`/`organiser` (`upsertFestConfig`). **Users-app change:** read it for the countdown, the edition label and the day → era mapping.

### 5.2 Eras and era content

**Today:**
- ✅ `UrjaEra` (`chapterNumber`, `chapterLabel`, `title`, `subtitle`, `navLabel`, `tagline`) is compiled in. These are brand and design constants: **keep them in code.**
- 🟡 Era hero cards are hard-coded in `HomeScreen.kt` (`eraHero(era)`): title, venue, kickoff text, CTA, reward text, live flag. For example AADI "Opening Ceremony: The Torch of Aadi", "Feb 18, 06:00 PM", "+150 🪙 Check-In". VIRASAT shows "+200", UDAAN "+100" and VIJAY "+300", which contradict the 150-point check-in rule.
- 🟡 `FestShowcase.hero`, `keyMoments` and `HYPE_PERCENT = 78` are sample.

**Proposed 🆕 `eraContent/{era}`:**

| Field | Type | Notes |
|---|---|---|
| `heroTitle` | string ≤ 60 | `\n` allowed |
| `heroMatchId` | string? | Venue, kickoff and live state come from the match (preferred) |
| `heroVenueText`, `heroKickoffText` | string? | Only when `heroMatchId` is unset |
| `primaryCta` | `TICKET` \| `WATCH_LIVE` \| `PREDICT` \| `NONE` | Maps to existing actions |
| `rewardText` | string? | The app warns if it promises points the rules don't award |
| `keyMoments` | `{ label ≤ 16, iconKey }[]` | optional |

### 5.3 Heritage sports (AADI / VIRASAT)

**Today 🟡 demo:** `HeritageSport`. 4 AADI (wrestling, archery, kalaripayattu, chaturanga) + 5 VIRASAT (kabaddi, kho-kho, mallakhamb, kushti, hockey). Route `SportDetail(sportId)`.

**Proposed 🆕 `heritageSports/{sportId}`:**

| Field | Type | Validation |
|---|---|---|
| `era` | `"AADI"` \| `"VIRASAT"` | only these two are listed by the Users app |
| `name` | string | 2–40 |
| `traditionalTitle`, `period`, `originRegion` | string | |
| `summary` | string | ≤ 240 |
| `historyStory`, `howItIsPlayed` | string | ≤ 1500 each |
| `urjaFormatAndRules` | string[] | 1–10 items, each ≤ 200 |
| `iconKey` | string | one of the pictogram keys bundled in the Users app (dropdown) |
| `linkedSportName` | string | Proposed: `linkedSportId` → `sports/{sportId}` |
| `factCheckedBy`, `factCheckedAt` | uid / Timestamp | 🆕 required before `published: true` (E5.1 "checked by a second person") |

### 5.4 Legends

**Today 🟡 demo:** `LegendProfile`, 8 entries (`leg_dhyanchand` … `leg_padukone`); route `LegendDetail(legendId)`. No images: `imageDescription` only (the app renders a monogram).

**Proposed 🆕 `legends/{legendId}`:** `name`, `sport`, `eraYears`, `headline` (≤ 60), `story` (≤ 1200), `keyStats` (string[] 1–6), `quote` (≤ 200, verifiable), `imageDescription` (accessibility text), `imageUrl?` 🆕 (Cloud Storage, rights cleared), `era` 🆕, `factCheckedBy`, + common fields.

### 5.5 Past editions, milestones, future champions

| Users-app model | Demo source | Shown on `main`? | Proposed collection 🆕 |
|---|---|---|---|
| `PastEdition` (`year`, `tagline`, `championCollege`, `runnerUpCollege`, `collegesCount`, `athletesCount`, `highlights[]`) | 4 editions, 2023–2026 | Loaded, but **no screen reads `store.pastEditions`** | `pastEditions/{year}`; college fields → `colleges` IDs |
| `TransformationMilestone` (`id`, `year`, `title`, `detail`) | 4 | Yes (UDAAN era detail) | `udaanMilestones/{id}` |
| `FutureChampion` (`id`, `name`, `discipline`, `badge`, `achievement`) | 5 | Yes (VIJAY era detail) | `futureChampions/{id}` |

### 5.6 Colleges and teams

**Today 🟡:**
- `AuthRepository.participatingColleges` is 10 hard-coded names. The profile form takes **college as free text** (≥ 3 chars), so leaderboards can't group by college reliably.
- Teams aren't entities. Matches store `teamA`/`teamAShort`/`teamB`/`teamBShort` as strings, and result validation compares `officialWinner` to `teamA`/`teamB` **by exact string**.

**Proposed 🆕 `colleges/{collegeId}`:** `name` (unique, 3–80), `shortName` (2–6 uppercase; becomes `teamAShort`), `city`, `emailDomains[]` (optional, suggests a college from the Google account), `logoUrl?`, + common fields.

**Proposed 🆕 `teams/{teamId}`:** `eventId`, `collegeId`, `name`, `shortName` (2–6), `players: { name, jerseyNo?, role? }[]` (feeds TOP_PERFORMER options), `registrationId?`.

**Users-app change:** the profile form picks from `colleges`; `users/{uid}` gains `collegeId` 🆕.

### 5.7 Sports and events

**Today 🟡 demo:** `SportEvent`, 9 events (`ev_kabaddi`, `ev_khokho`, `ev_archery`, `ev_wrestling`, `ev_hockey`, `ev_cricket`, `ev_basketball`, `ev_chess`, `ev_athletics`). The store has `registerTeamForEvent`, but **no screen on `main` calls it**. `sportsInterests` is a separate hard-coded list of 11 names. There is **no stable sport ID**: `matches.sport` is display text. #85 adds an optional `matches.sportId`.

**Proposed 🆕 `sports/{sportId}`:** `name` (e.g. `Athletics · 400m`), `category` (`TRADITIONAL` \| `MODERN`), `eraLink`, `iconKey`, `predictionsEnabled` (default true), `checkInEnabled` (default true).

**Proposed 🆕 `events/{eventId}`** (mirrors `SportEvent`):

| Field | Type | Validation |
|---|---|---|
| `name` | string | 3–60 |
| `sportId` | → `sports` | required |
| `category`, `eraLink` | enums | |
| `rulesSummary` | string | ≤ 300 |
| `minTeamSize`, `maxTeamSize` | int | 1 ≤ min ≤ max ≤ 50 |
| `scheduleLabel` | string | or derived from linked matches |
| `venueId` | → `venues` | `venueName` denormalised by the server |
| `prizePool` | string | free text |
| `maxSlots` | int ≥ 1 | |
| `slotsTaken` | int | **server-computed**; never edited by hand |
| `registrationOpen` | bool | |
| `registrationOpensAt`, `registrationClosesAt` | Timestamp? | 🆕 server-enforced deadline (E2.5) |
| `eligibility` | `{ collegeIds?, gender? }` | optional |

### 5.8 Venues and check-in geofences

**Today 🟡 demo:** `VenueInfo`, 6 venues (`v_cricket`, `v_akhada`, `v_bball`, `v_track`, `v_chess`, `v_archery`).
- `coordinatesLabel` is display text.
- `demoDistanceMeters` is a **fake distance shown in the UI**.
- Check-in is client-side: `Modals.kt` submits `distanceMeters = 22` for `m_cric_live`, against `PointsConfig.VENUE_GEOFENCE_METERS = 150`.
- No structured address or location, which also blocks accurate location text in announcements (noted in the 5 Dec draft).

**Proposed 🆕 `venues/{venueId}`:** `name` (3–60), `campusZone`, `lat` (−90…90), `lng` (−180…180) (`coordinatesLabel` derived), `addressText`, `mapsUrl?` (or built from lat/lng; E3.6), `sportsHosted[]` (or derived), `capacity` (≥ 0), `photoUrl?`, + common fields.

**📌 Decided (#85) `checkInSites/{sportId}`:** settings per sport, written only by the organiser dashboard (URJA Admin) and read by `getVenueCheckIn` / `startVenueCheckIn` / `claimVenueCheckIn`. No client access.

| Field | Type | Validation (#85) |
|---|---|---|
| `lat` | number | −90…90 |
| `lng` | number | −180…180 |
| `radiusMeters` | int | 25–2000 |
| `minStayMinutes` | int | 0–480. Affects **new** starts only. |
| `updatedAt` | Timestamp | server |
| `note` | string? | the seed script marks sample values here |

A missing or invalid doc means `NOT_OPEN`, never a crash. In URJA Admin:
- Pre-fill a site from the venue (copy `lat`/`lng`) and offer a map picker.
- On Android/iOS, **"Use my current location"** lets an organiser standing at the venue capture the point. This is the most reliable way to verify coordinates.
- Warn when a sport plays at more than one venue ([§11](#11-open-questions-for-the-product-owner) Q3).
- Require `isSample: false` 🆕 for production use.

### 5.9 Matches and fixtures

This is the core of R1 and R2.

**Today ✅ (Functions):** `matches/{matchId}`, with the schema enforced by `readMatch()` in `functions/src/matches.ts`. **Every field below is required unless marked optional.** A single malformed document makes `getMatches` throw `data-loss` for the **whole list**, so every write must be validated first.

| Field | Type | Today | Notes / validation |
|---|---|---|---|
| *(doc ID)* | string | ✅ | `[A-Za-z0-9_-]{1,128}`; exposed as `id`; push deep links use it (`matchId`) |
| `sport` | string | ✅ | display name; 🆕 derive from `sportId` |
| `stage` | string | ✅ | e.g. `Quarter-Final 1` |
| `dayNumber` | int | ✅ | ≥ 1; must exist in `festConfig.days` 🆕 |
| `dayLabel` | string | ✅ | **format:** `Day N · DD Mon` |
| `startTimeLabel` | string | ✅ | **format:** `hh:mm AM/PM IST` |
| `countdownLabel` | string | ✅ | 🆕 the Users app should compute it from `kickoffAt` |
| `clockOrDetail` | string | ✅ | live clock / situation text. **`publishMatchUpdate` can't change it today.** |
| `venueId`, `venueName` | string | ✅ | name denormalised from `venues` |
| `teamA`, `teamB` | string | ✅ | full names; **the winner must equal one of these exactly** |
| `teamAShort`, `teamBShort` | string | ✅ | 2–6 chars |
| `scoreA`, `scoreB` | string | ✅ | free text (`164/4`, `3`, `—`); in updates non-empty, ≤ 32 chars |
| `status` | `UPCOMING` \| `LIVE` \| `COMPLETED` | ✅ | only `UPCOMING → LIVE → COMPLETED`; `COMPLETED` is immutable |
| `isStreamed` | bool | ✅ | |
| `streamChannel` | string | ✅ | label |
| `streamViewers` | int | ✅ | 🆕 server-derived or dropped |
| `bonusQuestions` | array | ✅ | [§5.11](#511-prediction-settings-and-lock-rules); may be empty |
| `lockedAtLabel` | string? | ✅ | 🆕 replace with `lockedAt` Timestamp |
| `officialWinner` | string? | ✅ | set on completion; hidden before |
| `officialBonusAnswers` | map questionId → option | ✅ | set on completion |
| `kickoffAt` | Timestamp | ✅ **read only by `remindUpcomingMatches`** | not validated by `readMatch` and not returned by `getMatches`. **Required in practice:** without it no 15-minute reminder is sent. |
| `updatedAt`, `resultPostedAt` | Timestamp | ✅ server | |
| `sportId` | string? | 📌 #85 | needed for check-in; not returned to clients |

**Proposed additions 🆕:**
- `eventId`, `teamAId`, `teamBId`
- `era?` (optional override of the day → era mapping)
- `scheduledEndAt`
- `streamUrl`, `replayUrl`, `streamStatus`
- `predictionsEnabled`, `lockAt`
- `scorerUids`
- `resultType` (`NORMAL` \| `WALKOVER` \| `NO_RESULT` \| `DRAW`)
- `postponed` / `cancelled`
- `published`

**Write paths (all callables):**
- ✅ `publishMatchUpdate` (`organizer` claim):
  - `{ matchId, status: "LIVE" }` starts an `UPCOMING` match.
  - `{ matchId, status: "LIVE", scoreA, scoreB }` updates a `LIVE` match.
  - `{ matchId, status: "COMPLETED", scoreA, scoreB, officialWinner, officialBonusAnswers }` finalises a `LIVE` match.
- 🆕 `publishMatchUpdate` extension: optional `clockOrDetail` (≤ 80) and `notify` (bool) on LIVE updates; mirror `clockOrDetail` to `liveMatchFeed`.
- 🆕 `upsertFixture(match)` (`organiser`):
  - Creates or edits `UPCOMING` matches, derives labels and denormalised names, and rejects venue and team clashes.
  - Refuses team or question edits once predictions exist, unless `owner` confirms.
- 🆕 `importFixtures(rows, dryRun)` (`organiser`): bulk create from CSV. On Desktop, the file is picked locally and parsed in `sharedLogic`; the server returns a dry-run diff before committing.
- 🆕 `cancelMatch` / `postponeMatch` (`organiser`): void open predictions and notify.
- 🆕 `amendResult` (`owner`): the only way to change a `COMPLETED` match. Re-grades with reversing ledger entries.
- 🆕 `getAdminMatches` (staff): like `getMatches`, but includes drafts, `kickoffAt`, `sportId`, `scorerUids` and, after completion, results.

**Side effects to show in the UI (✅ today):**
- Every `matches/*` update runs `deliverMatchNotifications`. **Each LIVE score change pushes to every registered device.**
- The 15-minute reminder needs `status == "UPCOMING"` and `kickoffAt`.

### 5.10 Live score feed

**✅ Exists:** `liveMatchFeed/{matchId}`: `matchId`, `status`, `scoreA`, `scoreB`, `updatedAt`. Written atomically with `matches/*` by `publishMatchUpdate`; readable by any signed-in user; **not yet read by the Users app** (E3.4). It must never contain official answers or organiser-only data.

**🆕 Proposed:** add `clockOrDetail` and `lastEventText`. URJA Admin never writes it. The Users app listens while live screens are open and shows "last updated" when offline.

### 5.11 Prediction settings and lock rules

**Today:**
- ✅ Per-match `bonusQuestions[]`:

  | Field | Type | Validation (`readBonusQuestion`) |
  |---|---|---|
  | `id` | string | unique within the match |
  | `kind` | `WINNING_MARGIN` \| `TOP_PERFORMER` | only these two |
  | `prompt` | string | e.g. `Winning Margin`, `Player of the Match` |
  | `pointsReward` | int | demo: 150 (margin) / 200 (top performer) |
  | `options` | string[] | the official answer must be one of these exactly |
  | `officialAnswer` | string? | hidden until `COMPLETED` |

- ✅ The winner pick is `teamA` or `teamB`, worth `WINNER_POINTS` (100). The perfect-sweep bonus (100) needs the winner and **all** bonus questions correct, with at least one question (`DefaultPredictionGrader`).
- 🟡 **Lock rule:** `canPredict = status == UPCOMING`, enforced **client-side**. Predictions live in the client's `userStates` JSON. `savePrediction` (#53) was rolled back; `predictions/{uid}/matches/{matchId}` has a read rule but no writer.
- 🟡 Grading runs **in the Users app**, only for the demo "Simulate Final Result" button. Real results published by `publishMatchUpdate` grade nothing.

**Proposed 🆕:**
- Question editor per match:
  - The prompt defaults by kind and sport.
  - The reward defaults from `config/points`.
  - 2–6 unique options, each ≤ 40 chars. `TOP_PERFORMER` options are picked from `teams/*.players`.
- Server lock rules:
  1. Accept only while `status == UPCOMING` **and** `serverNow < lockAt` (default `kickoffAt`).
  2. Questions are frozen after the first prediction.
  3. `predictionsEnabled` per sport or match.
- Callables (re-ticket #53/#54): `savePrediction`, `getMyPredictions`, and a grading trigger on `LIVE → COMPLETED` (idempotent `prediction_{matchId}` ledger entries).
- An aggregate `predictionStats/{matchId}` (count + option distribution) replaces the hard-coded crowd split `HOME_PICK_PERCENT = 64` / `AWAY_PICK_PERCENT = 36`, and feeds an admin view.

### 5.12 Points configuration, tiers and ranks

**Today 🟡 compiled into the Users app** (`PointsConfig`):

| Constant | Value | Notes |
|---|---|---|
| `WINNER_POINTS` | 100 | |
| `MARGIN_POINTS` | 150 | demo margin reward |
| `TOP_PERFORMER_POINTS` | 200 | demo top-performer reward |
| `PERFECT_SWEEP_BONUS` | 100 | |
| `VENUE_CHECKIN_POINTS` | 150 | mirrored server-side by #85 |
| `SIGNUP_WELCOME_POINTS` | 100 | written client-side on first sign-in |
| `REGISTRATION_BONUS` | 50 | client-side |
| `VENUE_GEOFENCE_METERS` | 150 | superseded by `checkInSites.radiusMeters` |
| `MAX_CHECKINS_PER_DAY` | 5 | per IST day (#85) |

Also hard-coded:
- Reward tiers 250/500/800/1200/1500 (`UrjaAppStore.nextRewardTier*`, named after demo goodies).
- Rank ladder `FestShowcase.RANK_NAME = "Pack Hunter"` → `NEXT_RANK_NAME = "Alpha Wolf"` at 2000, the same for everyone.
- `waysToEarn`, including "+50 Fun-Zone QR Checkpoint" (**not implemented anywhere**).
- Client-side `claimInteractiveBonus`.

**Proposed 🆕 `config/points`** (`owner` only):
- `winnerPoints`, `defaultMarginPoints`, `defaultTopPerformerPoints`, `perfectSweepBonus`, `venueCheckInPoints`, `welcomeBonus`, `registrationBonus`: int 0–1000
- `maxCheckInsPerDay`: 1–20
- `rewardTiers`: `{ points, label, goodieId? }[]`
- `ranks`: `{ name, minPoints }[]`
- `waysToEarn`: `{ points, label }[]` (display; warns on mismatch with the rules)
- `frozen`: edits after Day 1 need `owner` + a reason

Functions read it when awarding; past awards are never recalculated.

### 5.13 Goodies, stock and redemptions

**Today 🟡 demo and client-side:**
- `GoodieItem` (`id`, `name`, `description`, `pointsCost`, `stock`, `tag`, `pickupDesk`): 6 sample items (`g_cafe`, `g_pins`, `g_sipper`, `g_vip`, `g_jersey`, `g_hoodie`).
- `redeemGoodie` in the Users-app store checks the client balance, decrements stock **locally only**, and generates the code `URJA27-<id suffix><seq>` on the device.
- Vouchers (`RedeemedVoucher`) live in `userStates`, with no fulfilment status. A seeded voucher appears for demo users.

**Proposed 🆕 `goodies/{goodieId}`:**
- `name` (3–50), `description` (≤ 160), `pointsCost` (1–100000)
- `stock` (≥ 0; **changed only by `adjustStock` / `redeemGoodie` transactions**)
- `tag` (≤ 12 uppercase), `pickupDesk`, `imageUrl?`
- `maxPerUser?`, `availableFrom/Until?`, `active`
- + common fields (sample goods can't be redeemed in production)

**Proposed 🆕 `redemptions/{redemptionId}`** (written only by `redeemGoodie`):
- `uid`, `goodieId`, `goodieName`, `pointsSpent`, `pickupDesk`
- `code` (unique, reserved in `voucherCodes/{code}` in the same transaction)
- `requestId` (idempotent retries)
- `status` `ISSUED` \| `COLLECTED` \| `CANCELLED`
- `createdAt`, `collectedAt?`, `collectedBy?`, `cancelledReason?`

**Callables:**
- `redeemGoodie({ goodieId, requestId })` (athlete): atomic balance + stock check, negative ledger entry `redeem_{id}`, issues the code.
- `adjustStock({ goodieId, delta, reason })` (`organiser`).
- `lookupVoucher({ code })` and `markVoucherCollected({ code })` (`desk`). On Android/iOS the desk can **scan the voucher QR with the device camera**; on Desktop, type the code or use a USB scanner.
- `cancelRedemption({ redemptionId, reason })` (`organiser`): refund + restock.

### 5.14 Notifications and announcements

**Today:**
- ✅ Automatic pushes (`functions/src/notifications.ts`):

  | Trigger | Category | Title / body |
  |---|---|---|
  | `UPCOMING → LIVE` | `liveUpdates` | "Match is live" / "{teamA} vs {teamB} has started." |
  | LIVE score change | `liveUpdates` | "{teamA} vs {teamB} — live update" / "Score: {a} - {b}" |
  | `→ COMPLETED` | `resultsPosted` | "Final result posted" / "{teamA} {a} - {b} {teamB}" |
  | `kickoffAt` in 14–15 min, `UPCOMING` | `matchStarting` | "Match starts in 15 minutes" |

  - Sent to every `users/*/notificationDevices/*` with `profileComplete == true` that was registered before the event.
  - Data `{ matchId, eventId }`; a tap opens `UrjaRoute.MatchDetail(matchId)` **inside the Users app**.
  - De-duplicated in `notificationDeliveries/{eventId}`; invalid tokens are deleted.
- ✅ Device doc: `token` (≤ 4096), `platform` (`android`\|`ios`), `profileComplete: true`, `updatedAt`.
- 🟡 **Category preferences are device-local** (`NotificationPrefs`: `matchStarting`, `resultsPosted`, `liveStreams`, `pointsAwarded`). The server sends every category to every device.
- 🟡 Manual campaigns go through the Firebase Console only (README: target the `profile_complete = true` audience).
- 🟡 The in-app inbox shows 4 hard-coded "SAMPLE" alerts (`FestShowcase.notifications`).
- 🟡 Real push deep links point at real match IDs, but the Users app holds demo matches, so they resolve to nothing until G1 is fixed.

**Proposed 🆕 `announcements/{announcementId}`:**

| Field | Type | Validation |
|---|---|---|
| `title` | string | 3–65 |
| `body` | string | 3–240 |
| `kind` | `MATCH` \| `GENERAL` \| `SCHEDULE_CHANGE` \| `STREAM_LIVE` \| `VENUE` \| `EMERGENCY` | |
| `matchId` | string? | deep link to `MatchDetail` |
| `route` | string? | other typed routes (`Schedule`, `Rewards`, `VenueDetail:{id}`, `SportDetail:{id}`) |
| `audience` | `{ all }` \| `{ collegeIds }` \| `{ eventIds }` \| `{ uids }` \| `{ category }` | |
| `sendAt` | Timestamp? | scheduled send |
| `status` | `DRAFT` \| `SCHEDULED` \| `SENT` \| `CANCELLED` | |
| `push` | bool | `false` = inbox only |
| `sentCount`, `failedCount` | int | server |
| `createdBy`, `approvedBy` | uid | |

- **Match announcement** (carried over from the 5 Dec draft):
  - The organiser picks a match.
  - The **server** builds the copy from trusted match and venue data: teams, stage, time in **IST** (event timezone, not the device's), venue name and concise location.
  - The organiser reviews it, then sends explicitly.
  - It goes to users who enabled match notifications (needs category sync, below). A tap opens `MatchDetail(matchId)` in the Users app; if sign-in is needed, the route resolves after sign-in.
  - It's blocked while the venue has no verified location data.
- `sendAnnouncement({ announcementId })` (`organiser`) reuses `sendMatchNotification`'s batching, token cleanup and idempotency (key `announcement_{id}`). Pushes are never sent from the admin client.
- The Users-app inbox reads `announcements` with `status == SENT`, replacing `FestShowcase.notifications`.
- **Throttle live-score pushes** 🆕: a minimum interval per match, or push only when the scorer sets `notify: true`.
- **Respect categories** 🆕: sync `categories` onto the device doc (the rules must allow the field) and filter on the server (E3.8).
- **Points-awarded and stream-live pushes** 🆕 from the grading, check-in, redemption and stream-status functions.

### 5.15 Live streams

**Today 🟡:** a match has `isStreamed`, `streamChannel` (label) and `streamViewers` (fake numbers). `LiveStreamScreen` shows the label and "{n} watching" over a **static bundled image** (`stream_cricket`): no player, no URL, no provider. `FestShowcase.STREAM_VIEWERS = "1.2K"`.

**Decisions carried from the 5 Dec draft:** the stream source is a **venue camera/encoder**. URJA Admin manages and monitors the stream session and its match metadata; it does **not** capture or broadcast from a phone camera. **No provider is chosen.** Run a time-boxed spike first (ingest protocol, playback URL format, access control, cost).

**Proposed 🆕** (on `matches/*` or `streams/{streamId}`):
- `streamUrl` (https; host allow-list in `config/streams`)
- `streamProvider` (`YOUTUBE` \| `HLS` \| `OTHER`)
- `replayUrl?`
- `streamStatus` (`SCHEDULED` \| `LIVE` \| `ENDED`, ideally confirmed by the provider)
- `streamChannel`
- `streamViewers`: drop, or fill it server-side from the provider; never typed in by hand

All changes go through a stream callable (`setMatchStream`). **Ingest keys never go in Firestore or any app build.**

### 5.16 Users and profiles

**✅ Exists `users/{uid}`** (written by the Users app, `FirebaseUrjaRepository.saveProfile`):

| Field | Type | Users-app validation (`completeProfile`) |
|---|---|---|
| `uid` | string | = doc ID |
| `signInMethod` | `"google"` | |
| `name`, `email` | string | from Google; the email is lowercased |
| `college` | string | free text ≥ 3, not `URJA 2027` |
| `rollNumber` | string | ≥ 3, not starting with `URJ27-` |
| `branch` | string | ≥ 2 |
| `phone` | string | exactly 10 digits |
| `sportsOfInterest` | string[] | default `["Cricket"]` |
| `passCode` | string | `URJA27-…`, generated client-side |
| `profileComplete` | bool | notification rules depend on it |
| legacy `profileJson` | string | older builds |

Rules: owner read/write only. **Nothing server-side validates these fields.**

**Admin needs 🆕** (via callables; rules stay owner-only):
- `listUsers({ query, collegeId, cursor })` and `getUser({ uid })` (`organiser`): profile, account, ledger, predictions, check-ins, redemptions, registrations.
- `setUserStatus({ uid, disabled, reason })` (`owner`).
- `exportUsers` (`owner`, audited). On Desktop it saves a CSV; on mobile it uses the share sheet.
- Server-side profile validation (`completeProfile` callable or field rules) and server-generated, unique `passCode`.
- Admins never edit `name`/`email`.

`userStates/{uid}` is **not trusted**. Use it for debugging only, never for balances or decisions.

### 5.17 Event registrations

**Today 🟡 client-only:** `EventRegistration` (`id`, `eventId`, `eventName`, `teamName`, `captainContact`, `members[]`, `status` `PENDING`|`APPROVED`|`REJECTED`, `submittedAtLabel`) lives in `userStates` JSON; two fake registrations are seeded; the +50 bonus is credited client-side; nothing can approve; no registration form on `main` calls it.

**Proposed 🆕 `registrations/{registrationId}`:**
- `eventId`, `captainUid` (from auth), `collegeId`
- `teamName` (2–40, unique per event)
- `captainContact` (≥ 7)
- `members: { name, rollNumber?, uid? }[]` (count within the team-size limits)
- `status` (`PENDING` \| `APPROVED` \| `REJECTED` \| `WITHDRAWN`)
- `reviewNote?`, `reviewedBy`, `reviewedAt`, `submittedAt`, `updatedAt`

**Callables:**
- `registerTeamForEvent` / `updateRegistration` / `withdrawRegistration` (athlete; before the deadline).
- `reviewRegistration({ id, status, note })` (`organiser`): on approval, creates or updates a team and recomputes `slotsTaken`. Bonus timing: [§11](#11-open-questions-for-the-product-owner) Q6.

### 5.18 Venue check-ins

**Today 🟡:** client-side ([§5.8](#58-venues-and-check-in-geofences)). `VenueCheckInRecord` + `CheckInStatus` (`PENDING`, `VERIFIED`, `DECLINED`) live in `userStates`; two fake records are seeded; the "Verify Check-In" button has an empty `onClick`.

**📌 Decided (#85 server, #86 Users app), awaiting PO Gate 1:**
- GPS only, decided instantly by the server; **no photo, no marshal review** (supersedes backlog E4.8's review queue).
- **Start** inside the radius while LIVE, then **claim** after `minStayMinutes` with a second in-radius fix, up to 6 h after start.
- At most 5 verified per IST day. +150 goes to `checkin_{matchId}`, atomically.
- Records: `checkIns/{uid}/matches/{matchId}`: `matchId`, `sportId`, `status` (`PENDING`|`VERIFIED`), `startedAt`, `startDistanceMeters`, `minStayMinutes`, `claimableAt`, `verifiedAt?`, `claimDistanceMeters?`, `pointsAwarded`. Owner read; no client writes.

**Admin needs 🆕:**
- A per-match dashboard: starts, pending and verified counts, and a rejection-reason histogram. Rejections write nothing by design, so log them to 🆕 `checkInAttempts` or structured logs.
- `getCheckInsForMatch` (`organiser`).
- `voidCheckIn({ uid, matchId, reason })` (`owner`): negative ledger entry.
- No approve action under #85.

### 5.19 Points ledger, accounts and leaderboards

**Today:**
- 🟡 The balance = Σ `pointsDelta` over the client's `userStates` transactions (`PointTransaction`: `id`, `title`, `source`, `pointsDelta`, `timestampLabel`, `detail`), with 7 seeded entries for demo users.
- 🟡 Leaderboards: 7 fake rows + the current user; colleges grouped from those; accuracy defaults to 80 %.
- ✅ Rules exist for `pointLedgers` (owner read) and `pointsAccounts` (no access), but nothing writes them on `main`.
- **There is no `getLeaderboards` callable on `main`**, so the R1 "points leader" screen depends on new backend work.

**Proposed 🆕 (server-owned):**

`pointLedgers/{uid}/transactions/{txId}`, with deterministic IDs:
- `welcome`
- `registration_{eventId}`
- `prediction_{matchId}`
- `checkin_{matchId}` (📌 #85)
- `redeem_{id}` / `refund_{id}`
- `adjust_{autoId}` (`ADJUSTMENT` 🆕, `owner`, reason required)
- `regrade_{matchId}_{n}`

Fields: `source`, `pointsDelta`, `title`, `detail`, `matchId?`, `createdAt`, `createdBy?`.

`pointsAccounts/{uid}`:
- `availablePoints`: the spendable wallet, Σ of all entries.
- `totalPoints`: leaderboard points. The 5 Dec draft and the rolled-back #54 design used **prediction-only** points; to confirm in [§11](#11-open-questions-for-the-product-owner) Q5.
- `predictionsGraded`, `predictionsWon`, `collegeId`, `displayName`, `updatedAt`.

Each ledger write updates the account atomically. **Invariant:** `availablePoints == Σ pointsDelta`.

`leaderboards/individual` and `leaderboards/colleges` are precomputed top-N; `getLeaderboards` and `getMyRank` are callables. **Never label the spendable wallet as leaderboard points.**

**Admin:** a leaderboard view (R1: the top individual entry, showing only display name, college and leaderboard points), a per-user ledger, `adjustPoints` (`owner`), and a freeze for final standings (`config/points.leaderboardFrozenAt`).

### 5.20 Audit log

**🆕 `adminAuditLog/{autoId}`:**
- `actorUid`, `actorEmail`, `role`, `platform` (`android`\|`ios`\|`desktop`)
- `action` (callable), `target` (path)
- `before`/`after` (redacted diff)
- `reason?`, `at` (server Timestamp)

Write-once by Functions, in the same transaction as the change. `owner` reads it in the app (R3); the 5 Dec draft asked whether R1 also needs a visible score-submission history ([§11](#11-open-questions-for-the-product-owner) Q15).

---

## 6. Admin workflows

### 6.1 Pre-fest setup (once, M4–M5)

1. `owner` bootstraps and grants roles ([§4.3](#43-granting-roles-)).
2. Fill in `festConfig/current`.
3. Create `colleges` → `sports` → `venues` (verified lat/lng, ideally captured on site with "use my location") → `events`.
4. Configure `checkInSites/{sportId}`, then walk each venue with a phone to confirm the radius.
5. Review and **freeze** `config/points`, tiers, ranks and ways to earn.
6. Add real `goodies` (stock, desks, images, `isSample: false`).
7. Enter era content, heritage sports, legends, milestones, champions and past editions, each **fact-checked by a second person** (E5.1).
8. Run the **sample-content check**: list every `isSample: true` document or demo ID (`m_*`, `ev_*`, `v_*`, `g_*`, `leg_*` from the demo set). Release is blocked until it's empty.

### 6.2 Publish the schedule

1. In the **Schedule** section (owner: all sports; coordinator: their sports), import fixtures (CSV, Desktop only for now) or create them one by one (`upsertFixture`, status `UPCOMING`).
2. Per fixture, set event, teams, venue, `dayNumber`, `kickoffAt` (IST), `stage`, stream and bonus questions. The server derives the labels and denormalised names.
3. Validation:
   - venue double-booking
   - team overlap
   - `kickoffAt` on the right fest day
   - 2–6 options per question
   - ~~scorer assigned~~ (superseded: organisers are picked per match, ticket #42, so a fixture has no scorer to check)
4. Set `published: true`. The Users app shows it on next load, or live after A13.
5. After publishing, edit time or venue through `upsertFixture` and offer a `SCHEDULE_CHANGE` announcement. Teams and questions lock once predictions exist.

### 6.3 Run a live match (scorer, typically on a phone)

1. **Start match** → `publishMatchUpdate({ matchId, status: "LIVE" })`. This:
   - locks predictions
   - opens check-in
   - sends the "Match is live" push
   - updates `liveMatchFeed`
   🆕 The dashboard flags matches still `UPCOMING` 10 minutes after `kickoffAt`; 🆕 `lockAt` closes predictions at kickoff anyway.
2. **Score updates** → `publishMatchUpdate({ matchId, status: "LIVE", scoreA, scoreB })`. Both scores are required every time (strings ≤ 32).
   - 🆕 Clock text and a `notify` flag go in the same call.
   - ⚠️ Today every change pushes to everyone, so batch updates until throttling ships.
3. The scorer screen uses large tap targets, + / − per side, and sport scoring buttons set by the owner. The API stays the same.

### 6.4 Finalise a result

1. **Finalise** → enter the final scores, choose the **winner** (`teamA` or `teamB`), and choose the official answer for **every** bonus question.
2. A confirmation screen shows the winner, scores and answers: **the result is immutable**.
3. `publishMatchUpdate({ status: "COMPLETED", … })` validates and commits atomically and sends "Final result posted". 🆕 Grading: each saved prediction is graded once, ledger entries are written, accounts and leaderboards update, and a "points awarded" push goes out.
4. Corrections only through 🆕 `amendResult` (`owner`, reason required, re-grade, notify).
5. Draws, no-results and walkovers aren't supported yet ([§11](#11-open-questions-for-the-product-owner) Q2).

### 6.5 Manage redemptions (desk, phone or Desktop)

1. The athlete shows the code or QR at the `pickupDesk`.
2. Scan (camera on mobile) or enter the code. `lookupVoucher` shows the item, the athlete, the status and the issue time.
3. Hand over the item → `markVoucherCollected`. A repeat attempt shows "already collected at {time} by {desk}".
4. Organisers watch stock (low-stock alert 🆕), restock (`adjustStock`), and cancel or refund (`cancelRedemption`).

### 6.6 Review check-ins

Under #85 nothing needs approving. Organisers set sites before matches, watch the per-match dashboard during play (an `OUTSIDE_RADIUS` spike usually means wrong coordinates or too small a radius), and void proven abuse (`owner`, audited).

### 6.7 Approve registrations

Filter by event and status → check members against the team-size and eligibility rules → **Approve** (creates the team, counts the slot) or **Reject** with a note. Registrations are read-only after `registrationClosesAt`.

### 6.8 Send notifications

1. Automatic match pushes need no action.
2. Match announcement ([§5.14](#514-notifications-and-announcements)): pick a match → review the server-built copy → send.
3. Other announcements: audience, deep link and optional schedule → preview → send.
4. `EMERGENCY`: sent immediately, pinned in the inbox.
5. Until `sendAnnouncement` ships, use the Firebase Console with the `profile_complete = true` audience.

### 6.9 End of day / end of fest

- Check that no match is stuck in `LIVE`.
- Freeze the leaderboard at closing.
- Export standings, redemptions and stock (audited).
- After the fest, write the edition into `pastEditions/{year}`.

### 6.10 Operational UX rules (all platforms)

Carried over from the 5 Dec draft; they apply to every admin action:
- Show loading while fixtures or callable results load.
- Show the **server-confirmed** state after every submission. Never optimistically claim success.
- After a failure, keep the last confirmed values visible, labelled stale, with when they were last updated.
- Show actionable messages for permission denied, invalid scores or results, invalid state transitions, and network failures. Map callable errors to typed reasons in `sharedLogic`.
- Disable duplicate submissions while a request is in flight. Retries must never create a second result or a partial update (the server enforces this; the client must not work around it).
- Make the current match status and the time of the last successful server update easy to tell apart.
- Desktop: a resizable window with a sensible minimum size, mouse and keyboard support (shortcuts for score entry), and layouts that reflow rather than stretching a phone layout. Phone and tablet: safe areas, system insets, large text.

---

## 7. Server-side vs admin-app responsibilities

| Concern | Where it lives | Status |
|---|---|---|
| Match state transitions, result validation, `liveMatchFeed` | `publishMatchUpdate` | ✅ |
| Clock text + push flag on live updates | `publishMatchUpdate` extension | 🆕 |
| Fixture create/edit/import, label derivation, clash checks | `upsertFixture`, `importFixtures` | 🆕 |
| Staff fixture list (drafts, `kickoffAt`, results) | `getAdminMatches` | 🆕 |
| Match pushes and reminders | `deliverMatchNotifications`, `remindUpcomingMatches` | ✅ |
| Announcements (match + general) | `sendAnnouncement` | 🆕 |
| Stream metadata | `setMatchStream` (+ provider integration after the spike) | 🆕 |
| Prediction save and lock | `savePrediction` | 🆕 (rolled back; re-ticket) |
| Grading and ledger | trigger on `LIVE → COMPLETED` | 🆕 (rolled back; re-ticket) |
| Leaderboards | `getLeaderboards`, `getMyRank` + scheduled rebuild | 🆕 |
| Check-in start/claim | `startVenueCheckIn` / `claimVenueCheckIn` | 📌 #85 |
| Welcome bonus | `awardWelcomeBonus` | 🆕 (today client-side) |
| Registrations | `registerTeamForEvent`, `reviewRegistration` | 🆕 |
| Redemption, stock, vouchers | `redeemGoodie`, `adjustStock`, `lookupVoucher`, `markVoucherCollected`, `cancelRedemption` | 🆕 |
| Users, roles, adjustments | `listUsers`, `getUser`, `setUserStatus`, `setAdminRole`, `adjustPoints`, `voidCheckIn` | 🆕 |
| Reference content CRUD (fest config, eras, sports, events, colleges, teams, venues, check-in sites, legends, editions, milestones, champions, goodies, points config) | admin CRUD callables (one per collection or a generic validated `upsertContent`) | 🆕 |
| Previews, CSV parsing, map picker, QR scanning, scorer keypad, typed validation reasons | URJA Admin app (`sharedLogic` + `shared`) | 🆕 |

**Never in any admin build:** direct Firestore writes, FCM sends, the stock field, Admin SDK credentials, or stream ingest keys.

---

## 8. Firestore rules changes

Proposed 🆕. The existing rules stay as they are. URJA Admin writes nothing directly ([§3](#3-design-principles)), so the new rules only add **reads** for the Users app. All writes stay closed (the Admin SDK in Functions bypasses rules).

```
function isSignedIn() { return request.auth != null; }

// Published reference content, read by the Users app (queries must filter on published/active/status).
match /festConfig/{doc}      { allow read: if isSignedIn(); allow write: if false; }
match /config/{doc}          { allow read: if isSignedIn(); allow write: if false; }
match /eraContent/{era}      { allow read: if isSignedIn() && resource.data.published == true; allow write: if false; }
match /heritageSports/{id}   { allow read: if isSignedIn() && resource.data.published == true; allow write: if false; }
match /legends/{id}          { allow read: if isSignedIn() && resource.data.published == true; allow write: if false; }
match /pastEditions/{id}     { allow read: if isSignedIn() && resource.data.published == true; allow write: if false; }
match /udaanMilestones/{id}  { allow read: if isSignedIn() && resource.data.published == true; allow write: if false; }
match /futureChampions/{id}  { allow read: if isSignedIn() && resource.data.published == true; allow write: if false; }
match /events/{id}           { allow read: if isSignedIn() && resource.data.published == true; allow write: if false; }
match /venues/{id}           { allow read: if isSignedIn() && resource.data.published == true; allow write: if false; }
match /colleges/{id}         { allow read: if isSignedIn(); allow write: if false; }
match /sports/{id}           { allow read: if isSignedIn(); allow write: if false; }
match /teams/{id}            { allow read: if isSignedIn(); allow write: if false; }
match /goodies/{id}          { allow read: if isSignedIn() && resource.data.active == true; allow write: if false; }
match /announcements/{id}    { allow read: if isSignedIn() && resource.data.status == 'SENT'; allow write: if false; }
match /predictionStats/{id}  { allow read: if isSignedIn(); allow write: if false; }
match /leaderboards/{id}     { allow read: if isSignedIn(); allow write: if false; }

// Owner-read / server-only
match /checkInSites/{sportId}            { allow read, write: if false; }   // 📌 #85
match /checkIns/{uid}/matches/{matchId}  { allow read: if isSignedIn() && request.auth.uid == uid; allow write: if false; } // 📌 #85
match /registrations/{id}                { allow read: if isSignedIn() && resource.data.captainUid == request.auth.uid; allow write: if false; }
match /redemptions/{id}                  { allow read: if isSignedIn() && resource.data.uid == request.auth.uid; allow write: if false; }
match /voucherCodes/{code}               { allow read, write: if false; }
match /adminUsers/{uid}                  { allow read, write: if false; }
match /adminAuditLog/{id}                { allow read, write: if false; }
```

Notes:
- Staff see drafts through admin callables, so no staff read rules are needed. That also suits Desktop, which talks to Functions over Ktor rather than through a Firestore SDK.
- `matches` stays fully closed. If the Users app needs a realtime fixture list, add a sanitised `fixturesPublic/{matchId}` projection written by Functions, rather than opening `matches`.
- `users/{uid}`: add field validation (types, lengths, 10-digit phone, no `role`/`organizer` fields).
- `notificationDevices`: allow a `categories` field once category sync ships ([§5.14](#514-notifications-and-announcements)).
- Every rule change ships with emulator rules tests (`functions/test/*.test.ts` pattern).

---

## 9. Users-app changes needed to consume admin data

Separate Users-repo tickets; URJA Admin is useless without them.

| # | Change | Replaces |
|---|---|---|
| A1 | `FirebaseUrjaRepository` overrides the `CatalogRepository` reads (`heritageSports`, `legends`, `pastEditions`, `udaanMilestones`, `futureChampions`, `events`, `venues`) | demo lists |
| A2 | Fixtures from `getMatches` (needs `dev.gitlive:firebase-functions` + the iOS linkage-package steps in #86); subscribe to `liveMatchFeed` on live screens | `getInitialMatches`, `simulateLiveScoreTick` |
| A3 | Derive countdown, day tiles and lock text from `kickoffAt` / `lockAt` (`getMatches` must return them) | label strings |
| A4 | `savePrediction` / `getMyPredictions`; remove client grading and seeded predictions | `userStates.predictions`, `finalizeMatchAndAutoGrade` |
| A5 | Ledger, balance and leaderboards from the server; remove seeded transactions and `getSeedLeaderboard` | client `transactions` |
| A6 | Goodies, redemption and vouchers from the server; show the voucher QR | demo goodies, client stock |
| A7 | Check-in via the #85 callables (#86) | `submitVenueCheckIn`, `distanceMeters = 22`, `demoDistanceMeters` |
| A8 | Registration form + callables | client and seeded registrations |
| A9 | Inbox from `announcements`; sync and honour `categories` | `FestShowcase.notifications` |
| A10 | `festConfig`, `eraContent`, `config/points` | `HomeScreen` constants, `eraHero`, `FestShowcase` constants, `nextRewardTier*` |
| A11 | Profile college from `colleges` (`collegeId`) | free text, `participatingColleges` |
| A12 | Stream player via `streamUrl` with an external-open fallback | static image |
| A13 | Live refresh (listeners or pull-to-refresh) | one-shot `loadInitialData()` |
| A14 | Remove or server-back `claimInteractiveBonus`, the cheer/hype counters and "+50 Fun-Zone QR" | client-only points / fake counters |

---

## 10. Gaps: needs a backend/admin source

Everything below is **demo data or hard-coded content with no backend source today**. Each needs a backend/admin source (or an explicit decision to keep it static).

| # | Item | Where it is today | Needs |
|---|---|---|---|
| G1 | **Fixtures in the Users app** | `DemoUrjaRepository.getInitialMatches` (8 demo matches) | Users app reads `getMatches` (A2); `upsertFixture` |
| G2 | **Fixture creation and editing** | No callable; `matches/*` only via the Admin SDK | `upsertFixture`, `importFixtures`, cancel/postpone |
| G3 | **Live scores in the Users app** | Demo ticker; `liveMatchFeed` exists but is unread | Subscribe to `liveMatchFeed` |
| G4 | **Live clock / detail text** | `publishMatchUpdate` can't change `clockOrDetail` | Extend the callable |
| G5 | **Draw / no-result / walkover / cancelled** | Not representable | `resultType`, cancel flow, grader rules |
| G6 | **Result corrections** | `COMPLETED` is immutable | `amendResult` + re-grade |
| G7 | **Sports with stable IDs** | Display strings; `sportsInterests` hard-coded | `sports/{sportId}`; `matches.sportId` (📌 #85) |
| G8 | **Events catalogue** | 9 demo `SportEvent`s | `events/{eventId}` |
| G9 | **Colleges** | 10 hard-coded names; free-text profile college | `colleges/{collegeId}` |
| G10 | **Teams and players** | Strings on matches; options typed per match | `teams/{teamId}` |
| G11 | **Venues and locations** | 6 demo venues, label-only coordinates, fake `demoDistanceMeters`, no address | `venues/{venueId}` with lat/lng + address |
| G12 | **Check-in geofences** | Client constant 150 m; fake 22 m | `checkInSites/{sportId}` from URJA Admin (📌 #85) |
| G13 | **Check-in verification and points** | Client-side; seeded fake records | #85 / #86 |
| G14 | **Prediction save and lock** | Client JSON; client `canPredict` | `savePrediction` + `lockAt` |
| G15 | **Prediction grading** | Client-side demo button only | Grading trigger |
| G16 | **Crowd prediction split** | `HOME_PICK_PERCENT = 64` / `AWAY_PICK_PERCENT = 36` | `predictionStats/{matchId}` |
| G17 | **Points config** | `PointsConfig` constants in the Users app | `config/points` |
| G18 | **Ledger and balance** | Client `transactions`; seeded entries | `pointLedgers` / `pointsAccounts` writers |
| G19 | **Welcome and registration bonuses** | Client-side | Server awards |
| G20 | **Interactive bonuses, hype and cheer counters** | `claimInteractiveBonus`, `campusHypeCount = 2847`, `crowdCheerTeamA/B` | Server source or removal |
| G21 | **Leaderboards** | 7 fake rows + current user; 80 % default accuracy; **no `getLeaderboards` on `main`** | `leaderboards/*`, `getLeaderboards`, `getMyRank` |
| G22 | **Reward tiers, rank ladder, ways to earn** | `nextRewardTier*`, `FestShowcase.RANK_*`, `waysToEarn` (incl. unimplemented "+50 Fun-Zone QR") | `config/points` |
| G23 | **Goodies and stock** | 6 sample goodies; local stock | `goodies/{id}` + `adjustStock` |
| G24 | **Redemption and vouchers** | Client codes; no fulfilment | `redeemGoodie`, `redemptions`, desk callables |
| G25 | **Registrations and approval** | Client JSON; seeded; no review; no form on `main` | `registrations` + `reviewRegistration` |
| G26 | **In-app inbox** | 4 hard-coded "SAMPLE" alerts | `announcements` |
| G27 | **Manual / match announcements** | Firebase Console only | `sendAnnouncement` |
| G28 | **Notification category preferences** | Device-local; ignored by the server | Sync + server filtering |
| G29 | **Points-awarded and stream-live pushes** | Not sent | From grading, check-in, redemption, stream status |
| G30 | **Live stream URLs, player, provider** | Label + static image; fake viewers; no provider | Provider spike; `streamUrl`, `replayUrl`, `streamStatus` |
| G31 | **Fest dates and countdown** | Hard-coded epoch millis in `HomeScreen.kt` | `festConfig/current` |
| G32 | **Edition label and day → era mapping** | `FestShowcase.edition`, `eraForDay` | `festConfig/current` |
| G33 | **Era hero cards and key moments** | `eraHero()`, `FestShowcase.hero/keyMoments`; inconsistent +100…+300 check-in rewards | `eraContent/{era}` |
| G34 | **Heritage sports** | 9 demo | `heritageSports/{id}` (fact-checked) |
| G35 | **Legends** | 8 demo, no images | `legends/{id}` |
| G36 | **Past editions** | 4 demo (not displayed on `main`) | `pastEditions/{year}` |
| G37 | **UDAAN milestones / VIJAY champions** | 4 + 5 demo | `udaanMilestones`, `futureChampions` |
| G38 | **Passport stamps and ticket stubs** | `FestShowcase.stamps`, `ticketStubs` (fixed codes, demo match IDs) | Derive from check-ins and a 🆕 ticket feature, or drop |
| G39 | **Venue "matches today", maps link, photos** | Not available | `matches.venueId` + `venues.mapsUrl` |
| G40 | **Admin roles, sign-in (incl. Desktop), audit** | Only a manually set `organizer` claim | `setAdminRole`, `adminUsers`, `adminAuditLog`, the Desktop auth flow |
| G41 | **Server-side profile validation and `passCode`** | Client-only checks; client-generated `passCode` | `completeProfile` callable or field rules |
| G42 | **Live updates without restart** | `loadInitialData()` once | Listeners / refresh (A13) |
| G43 | **Staff fixture view** | `getMatches` hides `kickoffAt`, drafts and `sportId` | `getAdminMatches` |

---

## 11. Open questions for the Product Owner

1. **Era per match:** keep "fest day N → era N" (`eraForDay`) or tag each match? The fest window is 18–22 Feb (5 days) for 4 eras; the demo matches say "Day 1 · 19 Feb" while the AADI hero says "Feb 18".
2. **Non-win results:** how are draws, no-results, walkovers and abandoned matches shown and graded?
3. **Check-in per sport vs per venue (#85):** which coordinates apply when a sport plays at two venues? Should the key be `{sportId}_{venueId}`?
4. **Marshal review:** confirm #85's GPS-only decision so backlog E4.8's "review queue" can be closed.
5. **Leaderboard basis:** prediction-only points (5 Dec draft / rolled-back #54), all points earned, or net of redemptions? (Today's Users app uses `totalEarnedPoints`, which excludes redemptions.)
6. **Registration bonus:** +50 on submission (today) or on approval?
7. **Live-score push volume:** time throttle, scorer-flagged key events, or starred-matches only?
8. **Teams:** one per college per event, or several (A/B)? Must players be app users?
9. **Points config mid-fest:** allowed, or frozen at Day 1?
10. **Profile college:** a strict list, or list + "Other"?
11. **Auto-lock at `kickoffAt`** even if the scorer hasn't pressed Start? (Recommended.)
12. **Admin accounts:** Google Workspace domain or allow-listed Gmail accounts?
13. **App Check on Desktop:** accept role claims + audit for Desktop, or limit high-risk actions (points adjustments, result amendments, role grants) to Android/iOS?
14. **Desktop OS and packaging** for the first release (Windows MSI? macOS DMG? Linux?), and how Android/iOS admin builds are distributed (internal testing tracks, TestFlight, enterprise)?
15. **R1 audit history:** do organisers need a visible score-submission history in the first release?
16. **Announcement copy:** fixed server template only, or organiser-written text too? Immediate only, or scheduled too?
17. **Phasing:** is R1 = match operations only (as in the 5 Dec draft) still right, given that schedule publishing (R2) is needed before real fixtures can exist at all?

---

## 12. Appendix: enums, formats and ID conventions

**Enums (string values exactly as stored or sent):**

| Enum | Values | Defined in |
|---|---|---|
| `UrjaEra` | `AADI`, `VIRASAT`, `UDAAN`, `VIJAY` | `UrjaModels.kt` |
| `MatchStatus` | `UPCOMING`, `LIVE`, `COMPLETED` (shown as "FINAL") | `UrjaModels.kt`, `matches.ts` |
| `BonusQuestionKind` | `WINNING_MARGIN`, `TOP_PERFORMER` | both |
| `SportCategory` | `TRADITIONAL`, `MODERN` (`ALL` = UI filter) | `UrjaModels.kt` |
| `RegistrationStatus` | `PENDING`, `APPROVED`, `REJECTED` (+ `WITHDRAWN` 🆕) | `UrjaModels.kt` |
| `CheckInStatus` | Users app: `PENDING`, `VERIFIED`, `DECLINED`; server (#85): `PENDING`, `VERIFIED` | `UrjaModels.kt`, #85 |
| Check-in state | `NOT_OPEN`, `AVAILABLE`, `PENDING`, `VERIFIED`, `EXPIRED` | #85 |
| Check-in `details.reason` | `NOT_LIVE`, `NOT_OPEN`, `ALREADY_VERIFIED`, `NO_START`, `TOO_EARLY`, `WINDOW_EXPIRED`, `DAILY_LIMIT`, `OUTSIDE_RADIUS`, `INACCURATE_FIX`, `STALE_FIX`, `MOCK_LOCATION`, `INVALID_FIX` | #85 |
| `PointSource` | `PREDICTION`, `ATTENDANCE`, `BONUS`, `REDEMPTION` (+ `ADJUSTMENT` 🆕) | `UrjaModels.kt` |
| Push category (server) | `matchStarting`, `liveUpdates`, `resultsPosted` | `notifications.ts` |
| Notification prefs (Users app) | `matchStarting`, `resultsPosted`, `liveStreams`, `pointsAwarded` | `NotificationPrefs` |
| Device `platform` | `android`, `ios` | `firestore.rules` |
| Admin `role` 🆕 | `owner`, `organiser`, `scorer`, `desk`, `viewer` | this spec |

**Display-string formats the Users app parses today** (keep them exact until it derives labels itself):
- `dayLabel`: `Day {n} · {DD} {Mon}` (e.g. `Day 1 · 19 Feb`). The schedule uses the text after `·`.
- `startTimeLabel`: `{hh}:{mm} {AM|PM} IST` (e.g. `03:30 PM IST`). The schedule strips ` IST`.
- `countdownLabel`: free text; the demo uses `LIVE NOW` / `COMPLETED`.
- Scores: free text ≤ 32 chars, non-empty in updates; `—` before the start.

**IDs:**
- `[a-z0-9_-]`, ≤ 128, immutable, never reused.
- Suggested: matches `{sportId}_{stage}_{n}` (e.g. `cricket_qf_1`), events `ev_…`, venues `v_…`, goodies `g_…`, legends `leg_…`, colleges `col_…`, teams `team_…`.
- **Don't reuse demo IDs** (`m_cric_live`, `ev_kabaddi`, `v_cricket`, `g_pins`, …), so leftover sample data is easy to detect.

**Timezone:** store UTC `Timestamp`s; show and enter times in IST (Asia/Kolkata, UTC+05:30) on every platform, whatever the device's timezone. Daily limits use the IST calendar day.

---

## 13. Changes from the 5 Dec Organiser App draft

The previous file at this path ("URJA Organiser App", planning draft, 5 Dec 2026) is replaced by this spec.

**Carried over:**
- Android, iOS and Desktop targets; KMP + Compose Multiplatform (now set in the `URJA Admin` repo's `ARCHITECTURE.md`).
- `organizer: true` as the server authorization boundary. Claims are granted outside the app's normal flows, and hiding a button is not security.
- Callables only; no direct `matches` writes; failed requests change nothing.
- Match operations: start, live scores, finalise with a winner and every bonus answer, immutable results.
- Points leader by leaderboard points, never by wallet balance.
- Match announcements built server-side from trusted data, in event time (IST), opening `MatchDetail` in the Users app.
- Venue-encoder streaming, with no device-camera broadcast and a provider spike first.
- The error, connectivity and Desktop-layout rules ([§6.10](#610-operational-ux-rules-all-platforms)).
- The testing expectations: organiser and non-organiser access on emulators, invalid inputs, unchanged documents after failures, all three platforms (or the untested one named).

**Corrected against `main` (6 Dec 2026):**
- Live score updates on a `LIVE` match **are** supported by `publishMatchUpdate` today, and `liveMatchFeed` **exists**. The draft called both planned (#61).
- `getLeaderboards` **does not exist** on `main` (rolled back). The points-leader view needs new backend work.
- A push backend **does exist** for automatic match events (FCM via Functions). There is still no announcement-send callable.

**Extended:** scope now covers schedule and content management, fest operations, roles beyond `organizer`, an audit log, and the full gap list. These are phased as R2/R3 ([§1](#1-purpose-scope-and-release-phasing)), and the draft's "first release = match operations only" stays as R1.

---

*Prepared from the URJA Users repository (`main` @ `e6900db`, 6 Dec 2026): `CLAUDE.md`, `README.md`, `docs/PRD.md`, `docs/BACKLOG.md`, `docs/tickets/52–55, 85, 86`, `handoffs/ticket-52/65/69`, `model/UrjaModels.kt`, `data/*.kt`, `state/UrjaAppStore.kt`, `ui/content/FestShowcase.kt`, relevant `ui/screens/*.kt`, `firestore.rules`, `firebase.json`, `functions/src/{index,matches,notifications}.ts` and `functions/README.md`; the `URJA Admin` repo's `README.md` and `ARCHITECTURE.md`; and the 5 Dec Organiser App draft. Contains no credentials or project identifiers.*
