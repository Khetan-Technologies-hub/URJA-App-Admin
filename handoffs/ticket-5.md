# Handoff — Ticket #5

**Ticket:** #5 — [Core] Sign in with Google and gate the app by admin role
**Branch:** `ticket-5-google-sign-in` (base `main`)

## Summary

Organisers now sign in with Google, and the app shows only the sections their claims allow.
All three platforms share one Firebase Auth path in `sharedLogic`, `FirebaseRestAuth`, which
calls two REST endpoints: `accounts:signInWithIdp` to sign in and the secure-token endpoint to
refresh.

`AuthRepository` owns the session and is the app's `FirebaseIdTokenProvider`. It:
- forces a token refresh after sign-in and after a PERMISSION_DENIED callable response;
- restores a stored session at launch;
- clears tokens and state on sign-out.

The role rules live in `sharedLogic`:
- a known `role` claim wins;
- `organizer: true` with no `role` means **Organiser** (PO decision for this ticket);
- no claim means an access-denied screen that never calls admin operations.

Each platform supplies only Google sign-in and a secure token store, wired at its entry point:
- **Android:** Credential Manager + Android Keystore.
- **iOS:** GoogleSignIn SDK + Keychain, via a Swift bridge.
- **Desktop:** a system-browser loopback flow with PKCE + the OS credential store.

The UI follows a `ui-ux-pro-max` pass: sign-in, restoring, access-denied and account-menu screens
replace the temporary "Preview as" role menu from #4.

## Files changed

**sharedLogic: auth core, rules, config**
- `auth/FirebaseRestAuth.kt`: sign-in and refresh over the Firebase Auth REST API (emulator-aware); maps REST error codes to typed reasons.
- `auth/AuthRepository.kt`: the session owner and `FirebaseIdTokenProvider`.
  - Exposes `AuthState`.
  - Covers restore, sign-in, check again, refresh-after-denied and sign-out.
  - Refreshes the token 5 minutes before it expires.
- `auth/AdminClaims.kt`: decodes claims from the ID token without verifying it (the server verifies); `resolveAdminRole` with the organizer→Organiser fallback.
- `auth/AuthState.kt`: `AuthState` (Restoring, SignedOut, SigningIn, SignedIn, AccessDenied) and `SignInError`, each reason with one i18n message.
- `auth/AuthPlatform.kt`: the `GoogleIdTokenSource` and `SecureTokenStore` platform interfaces.
- `auth/StoredSession.kt`: the persisted record, which holds the refresh token and last known claims only, never the ID token.
- `auth/AdminServices.kt`: the manual composition root (auth + callable client), plus a no-HttpClient constructor for Swift.
- `iosMain/auth/IosGoogleSignIn.kt`: a callback bridge interface that Swift implements, adapted to `GoogleIdTokenSource` (no `expect`/`actual`).
- `config/FirebaseFunctionsConfig.kt`: adds `apiKey`, `authEmulatorUrl`, the Auth endpoint URLs, and `fromSettings`, which returns `null` when settings are missing.
- `data/FirebaseCallableClient.kt`: an `onPermissionDenied` hook that runs on PERMISSION_DENIED/403. The request is never retried.
- `navigation/Section.kt`: `canAccess` / `hasAdminAccess` helpers.
- `model/UserSession.kt`: adds `email`.
- `i18n/Strings.kt`, `EnglishStrings.kt`: sign-in, error, access-denied and account strings; the role-preview strings are removed.

**sharedLogic tests**
- `commonTest/auth/AdminClaimsTest.kt`:
  - role resolution: role wins, organizer-only, unknown role, no claims;
  - JWT decoding, including a string `"true"` that must not count as the organizer flag;
  - the stored-session round trip.
- `commonTest/auth/AuthRepositoryTest.kt`, against a scripted REST backend:
  - sign-in forces a refresh; access denied; check again; offline and revoked restore;
  - token caching and forced refresh; demotion after a denied call; sign-out clears state;
  - the REST request format and error mapping.
- `commonTest/data/FirebaseCallableClientTest.kt`: a denied call triggers one refresh and no retry.
- `jvmTest/auth/AuthEmulatorTest.kt`: an opt-in end-to-end test against the Firebase Auth emulator with organizer and non-organizer accounts.

**shared: UI**
- `ui/auth/AuthGate.kt`: the root. It restores once, shows the screen for each state, and keys the shell by user so per-session UI state resets.
- `ui/auth/SignInScreen.kt`: one "Continue with Google" action. On Desktop it shows a browser hint, a waiting state and Cancel. Errors are typed; a cancelled sign-in is shown quietly.
- `ui/auth/AccessDeniedScreen.kt`: the signed-in email, **Check again** (forced refresh) and **Sign out**.
- `ui/auth/AccountMenu.kt`: an avatar menu with name, email and role, plus Sign out behind a confirmation.
- `ui/shell/AppShell.kt`: takes the real `UserSession`. The "Preview as" menu is removed and the account menu and an offline-role notice are added.
- `App.kt`: `App(services, browserSignIn)`.
- `iosMain/MainViewController.kt`: takes `AdminServices`.
- `ui/components/Banners.kt`: adds `NoticeBanner`.
- `ui/theme/UrjaDimens.kt`: adds `authCardMaxWidth`.

**Android**
- `UrjaAdminApplication.kt`: builds `AdminServices` once per process and tracks the resumed activity for Credential Manager.
- `auth/CredentialManagerGoogleSignIn.kt`: Google ID token from Credential Manager using the Web client ID; maps errors to typed reasons.
- `auth/KeystoreTokenStore.kt`: session encrypted with an AES-GCM key kept in the Android Keystore.
- `MainActivity.kt`: passes the services to `App`.
- `AndroidManifest.xml`: INTERNET permission, the Application class, and `allowBackup="false"`.
- `src/debug/AndroidManifest.xml`: cleartext traffic for the emulators, debug builds only.
- `build.gradle.kts`: Credential Manager and googleid dependencies; `BuildConfig` fields read from `local.properties` or the environment.

**Desktop**
- `auth/LoopbackGoogleSignIn.kt`: the OAuth flow for installed apps.
  - Uses PKCE S256, checks the `state` value, and opens the system browser.
  - Listens once on `127.0.0.1` for the redirect, with a 5-minute timeout.
  - Exchanges the code for Google's ID token.
- `auth/OsCredentialTokenStore.kt`: Windows Credential Manager, macOS Keychain or Linux Secret Service, via java-keyring.
- `main.kt`: builds the services from the generated `urja-config.properties`.
- `build.gradle.kts`: generates that resource from `local.properties` or the environment at build time; adds java-keyring and serialization.
- Tests:
  - `LoopbackGoogleSignInTest.kt` simulates the browser and Google's token endpoint. It checks that the PKCE verifier matches, that a wrong `state` is ignored, that denied consent counts as cancelled, and that `invalid_client` counts as not configured.
  - `OsCredentialTokenStoreTest.kt` round-trips an entry through the real OS store under a throwaway name.
  - `LayoutSnapshotTest.kt` renders the new sign-in and access-denied screens and an offline-role shell.

**iOS**
- `GoogleSignInBridge.swift`: the GoogleSignIn SDK behind the Kotlin bridge; maps cancel and network errors.
- `KeychainTokenStore.swift`: Keychain storage with `AfterFirstUnlockThisDeviceOnly`.
- `AppSettings.swift`: reads settings from Info.plist and builds the services.
- `iOSApp.swift`, `ContentView.swift`: pass the services through and handle the Google redirect URL.
- `Info.plist`: setting keys and the reversed-client-ID URL scheme.
- `Config.xcconfig`, `Secrets.xcconfig.example`: empty defaults plus an optional `#include? "Secrets.xcconfig"`.

**Build, config and docs**
- `gradle/libs.versions.toml`: credentials 1.5.0, googleid 1.1.1, java-keyring 1.0.4.
- `.gitignore`: `Secrets.xcconfig`, `GoogleService-Info.plist` and `google-services.json`.
- `local.properties.example`: every setting key, with no values.
- `ARCHITECTURE.md`: a new "Sign-in" section (shared core, per-platform adapters, storage, config).
- `README.md`: sign-in setup, the emulator steps and the test commands.
- `docs/design-system.md`: a "Sign-in and access screens" section and the `NoticeBanner` row.

## How to test

1. Unit and UI tests:
   ```
   ./gradlew :sharedLogic:jvmTest :shared:jvmTest :desktopApp:test :sharedLogic:testAndroidHostTest :shared:testAndroidHostTest
   ```
   Snapshots are written to `desktopApp/build/layout-snapshots/` (`sign-in-*`, `access-denied-*`, `shell-organiser-offline`).
2. Auth emulator, end to end:
   ```
   firebase emulators:start --only auth --project demo-urja-admin
   URJA_AUTH_EMULATOR=http://127.0.0.1:9099 ./gradlew :sharedLogic:jvmTest --tests '*AuthEmulatorTest*' --rerun
   ```
   This test creates an organizer account and a no-claim account. It then checks that:
   - the organizer reaches Matches, and the session restores from storage;
   - a later `role: scorer` claim is picked up by a forced refresh;
   - sign-out clears the store;
   - the other account gets access denied.
3. Android build: `./gradlew :androidApp:assembleDebug`.
4. Real sign-in needs settings; see the next section. Fill `local.properties` from `local.properties.example`, then:
   - **Desktop:** `./gradlew :desktopApp:run` opens the browser for Google sign-in, then the shell, or access denied for an account with no claim. Sign out from the avatar menu and relaunch to check that the session is not restored.
   - **Android:** run on a device signed in to Google. Expect the Credential Manager sheet, then the shell. Relaunch to check the session restores.
   - **iOS (macOS only):** add the GoogleSignIn-iOS Swift package to the iosApp target, create `Secrets.xcconfig`, and run from Xcode.
   - **Without settings:** the app starts and sign-in shows "Sign-in isn't set up in this build".

## Acceptance criteria

- [ ] **Sign-in, session restore and sign-out work on Android, iOS and Desktop.** **Met on Android and Desktop; iOS not tested.**
  - **Android, on real devices against production `urja-sports-fest` (8 Dec):** Samsung Galaxy A15 phone (bottom bar) and Lenovo TB336ZU tablet (navigation rail).
    - Credential Manager sign-in with the owner account reached all five sections, and the account menu showed **Role: Owner**.
    - After a force-stop, the app relaunched straight into the sections (session restored).
    - The stored session is ciphertext only; no token, email or claim is in plain text.
    - Sign-out (with confirmation) emptied the store, and a relaunch showed the sign-in card.
    - No crashes or app errors in logcat on either device.
  - **Desktop, on Windows against production:**
    - Browser sign-in reached the Owner sections.
    - Session restore was checked from the session saved in Windows Credential Manager: the session was found, a fresh token came back, and the role was re-read. That stored session belonged to a no-role account (`akhetan_be25@…`), so restore correctly led to access denied.
  - **Shared flow:** also verified against the Auth emulator. The Desktop OAuth mechanics are covered by a simulated-browser test.
  - **iOS:** code-complete but **not built or tested**. This machine is Windows, and the iOS build needs macOS/Xcode.
- [x] **An account with `organizer: true` reaches the match sections; an account without any claim sees access denied.** Met: `AdminClaimsTest`, `AuthRepositoryTest` and the emulator test. In production, the bootstrapped owner (`role: owner`, `organizer: true`) reached all sections on Android and Desktop. Access denied for a real no-claim account was also confirmed in production on Desktop, through session restore.
- [x] **Role-to-section rules live in `sharedLogic` and are unit-tested.** Met: `resolveAdminRole`, `visibleSections`, `canAccess` and `hasAdminAccess` in `sharedLogic`, with tests.
- [x] **No client secret, service-account key or token is committed; Firebase settings come from `FirebaseFunctionsConfig`.** Met.
  - Every value comes from `local.properties`, the environment or `Secrets.xcconfig`, which are git-ignored; only `.example` files with empty values are committed.
  - The API key and emulator URL were added to `FirebaseFunctionsConfig`.
- [x] **Tested against the Firebase Auth emulator with organizer and non-organizer accounts.** Met: `AuthEmulatorTest` passed against a local Auth emulator (Firebase CLI 15.22.0).

## Deviations / decisions

- **Shared REST core instead of the Firebase SDKs on Android and iOS.** The developer agreed to this. Desktop has no Firebase SDK, so the REST path was needed anyway; using it everywhere gives one tested code path for all three platforms. It also lets the app own its token storage (Keystore-encrypted on Android), so the storage requirement doesn't depend on how a Firebase SDK version stores its session. The trade-off is that App Check (§4.4) isn't wired yet and would need the Firebase SDK or a REST App Check exchange later.
- **`organizer: true` with no `role` resolves to Organiser** (PO decision for this ticket). A known `role` claim always wins, and an unknown `role` falls back to the organizer flag.
- **PERMISSION_DENIED refreshes the token and re-reads the role, but does not retry the call.** A retry could send a consequential action twice. The caller still gets the original error.
- **Offline restore:** if the refresh fails because of the network, the last known role is shown with a "role last checked when you were online" notice. Admin calls still need a fresh token, so they fail until the device is back online. A revoked or expired session signs out and clears storage.
- **Only the refresh token and claims are persisted**, never the ID token. This keeps the record small enough for Windows Credential Manager, and every restore refreshes the session anyway.
- **Desktop settings are compiled into a generated resource at build time.** Google treats a Desktop OAuth client secret as non-confidential, but it is still kept out of the repository.
- **The sign-in button uses the account icon, not the Google "G" mark**, because `material-icons-core` has no Google logo. Noted in `docs/design-system.md`.
- **Firebase SDK on Android, for other features only** (developer decision, after the PR opened). The `google-services` plugin and the Firebase BoM are set up. The plugin is applied only when the git-ignored `androidApp/google-services.json` is present, so clones without it still build. No Firebase product library is added yet, and sign-in stays on the REST core.
- **Unexpected sign-in errors are contained** (manager review). Any exception other than a typed sign-in failure or cancellation now ends as "Google sign-in failed" instead of crashing the app. Covered by `unexpectedPlatformErrorIsReportedNotThrown`.
- **Tablet navigation follows orientation** (developer request, 8 Dec).
  - Phones and tablets use a bottom bar in portrait and a rail in landscape. The rail's items share its full height.
  - Desktop windows still choose by width.
  - The rail is 104 dp and grows with the font size, so "Announcements" no longer overflows.
  - Covered by `NavLayoutTest` and new snapshots, and checked on the Lenovo tablet in both orientations: the selection survives rotation.
- **The Android `allowBackup` setting is now `false`.** The Keystore key can't be restored on another device anyway.

## Open questions / follow-ups

- **First owner bootstrapped (8 Dec):** `khetantechnologies@gmail.com` was made owner in production with `bootstrap-owner.mjs`. Further roles go through `setAdminRole`, which needs the #95 Functions deployed.

- **Settings needed** before real sign-in can be tested:
  - Firebase Web API key;
  - Web OAuth client ID (for Android);
  - Desktop OAuth client ID and secret;
  - iOS client ID and its reversed form.

  Is the Admin app on the same Firebase project as the Users app (`urja-sports-fest`)?
- **iOS:** someone with a Mac needs to add the GoogleSignIn-iOS Swift package to the Xcode project, which can't be edited reliably from Windows, then build and run the iOS app.
- **App Check** (§4.4, open question Q13) isn't wired. It needs a decision on how to do App Check alongside the REST auth core.
- **`viewer` role:** the developer raised whether R1 needs it, since its dashboards arrive in R3. This is for the PO.
- **Backend:** the `role` claim (URJA-App#95) and `setAdminRole` (§4.3) are still pending. Until they land, every admin account is either an Organiser (via `organizer`) or denied.
