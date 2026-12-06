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

This architecture setup does not implement sign-in, match operations, notifications, or
streaming yet. Platform Firebase-auth adapters and product features should be added with their
approved feature work; no credentials or privileged tokens belong in the app.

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
