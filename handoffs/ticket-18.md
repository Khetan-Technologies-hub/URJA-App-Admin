# Handoff — Ticket #18

**Ticket:** #18 — [Admin] Manage admin roles and view the audit log
**Branch:** `ticket-18-roles-audit-log` (base `main`)
**Needs backend:** Khetan-Technologies-hub/URJA-App#136 (`listAdminUsers`), opened for this ticket and merged on 9 Dec 2026. `setAdminRole` and `getAuditLog` are on URJA-App `main` (#95). Deploy the Functions before releasing this screen.

## Summary

Owners now have a working **Roles** section with two tabs.

- **Admins:** a form to grant or change a role by email (Owner, Organiser, Scorer, Desk, Viewer), with an optional reason. Under it, a list of every admin account: active ones first, then revoked ones.
  - Each other account has **Change role**, which fills in the form, and **Remove role**, behind a destructive confirmation.
  - A banner explains that a change takes effect when the person's sign-in next refreshes (within an hour), or at once if they sign out and in again.
  - A change shows as saved only after `setAdminRole` confirms it. The line says when it was confirmed, or that the account already had that role.
- **Audit log:** newest first, with **Load older entries**. Each entry shows the action, IST time, actor email, role and platform, target, reason, and the redacted before → after of each changed field.
  - Filters: person (email or uid), action (the actions seen in the loaded entries) and date (all, today, last 7 days, last 30 days, on the IST calendar).

Everything except the screen is in `sharedLogic`. It also adds a shared admin-callable error type that later Admin tickets (#12, #14, #19, #20 …) can reuse.

## Files changed

**Shared logic — `sharedLogic/src/commonMain/.../`**
- `data/AdminCallError.kt` (new): `AdminCallError` maps callable statuses to typed reasons. `INVALID_INPUT`, `NOT_ALLOWED_NOW` and `NOT_FOUND` also show the server's message. `AdminCallException` carries the reason, the server message and `details.field`. `callAdmin` wraps `FirebaseCallableClient` (a `null` client means NOT_CONFIGURED). `unexpectedAnswer` reports an answer with the wrong shape as `DATA_PROBLEM`, never as success.
- `data/JsonFields.kt` (new): typed readers for callable answers, `parseIsoMillis`, and `displayText` for audit values.
- `model/AdminPlatform.kt` (new): `android`/`ios`/`desktop`, sent with every admin write for the audit log.
- `roles/RolesModels.kt` (new): `AdminUser`, `RoleChangeResult`, `AuditEntry`, `AuditPage`, `FieldChange`, and `AuditEntry.changes()`, which lists only the fields that differ.
- `roles/RolesRepository.kt` (new): `RolesRepository` and `CallableRolesRepository`, which call `listAdminUsers`, `setAdminRole` and `getAuditLog`. `setAdminRole` sends `{ email, role | null, platform, reason? }` and accepts only an answer whose `role` matches the request.
- `roles/RoleRules.kt` (new): `validateRoleChange` returns `RoleChangeBlockReason`s:
  - not an owner;
  - email empty or invalid (the server's own regex and 254-character limit);
  - reason over 500 characters;
  - self-demotion.
- `roles/AuditFilter.kt` (new): `AuditFilter`, `AuditDateRange`, `filterAudit`, `auditActions`.
- `roles/RolesStore.kt` (new), the use case:
  - one change at a time; a second call while one is in flight returns `Ignored`;
  - success only from the server's answer;
  - after a confirmed change it reloads the admin list and the first audit page. If a load was already running it waits for it and then reloads, so the change is always shown;
  - a failed load keeps the last list, marked stale;
  - `loadMoreAudit` appends the next page.
- `matches/IstTime.kt`: `dayIndex`, `formatDate` and `formatDateTime` on the IST calendar.
- `auth/AdminServices.kt`: `roles`.
- `i18n/Strings.kt`, `i18n/EnglishStrings.kt`: 64 keys (`call_error_*`, `roles_*`, `audit_*`).

**Shared UI — `shared/src/commonMain/.../`**
- `ui/roles/RolesScreen.kt` (new): the two-tab screen described above. Content is centred at `formMaxWidth`, so Desktop doesn't stretch it.
  - Confirmation dialogs stay locked from Confirm until they close: after the server has answered and both lists have reloaded.
  - The reason field belongs to the grant form. It is cleared after a confirmed change, and **Remove role** sends no reason, so a typed reason can't be recorded against a different change.
  - The outcome line is a polite live region.
  - If the session isn't an owner, it shows an owner-only message and never calls the server.
- `ui/components/UrjaFilterChip.kt` (new): the fixture screen's chip style as a shared component, with a 48 dp target and a check mark when selected.
- `ui/shell/AppShell.kt`: Roles section shows `RolesScreen` when given a `RolesStore`.
- `ui/auth/AuthGate.kt`: builds a `RolesStore` per signed-in owner; takes `roles` and `platform`.
- `App.kt`: new `platform` parameter (defaults: Desktop when `desktop`, else Android).
- `iosMain/MainViewController.kt`: passes `AdminPlatform.IOS`.

**Tests**
- `sharedLogic/src/commonTest/.../roles/RolesTest.kt` (14 tests against a mocked server):
  - request bodies, parsing, and a mismatched role in the answer treated as failure;
  - error mapping with server messages, and audit paging with the diff;
  - every rule, and the filters on IST days;
  - the store: confirm then reload, blocked without a call, a double send ignored, a change still reloading both lists when loads were already running, stale after a failed refresh, a failed change keeping the server message, and load more.
- `desktopApp/src/test/.../RolesScreenUiTest.kt`: clicks through the real screen against an in-memory server:
  - grant Scorer through the dialog and see it confirmed;
  - self-demotion disabled by the shared rule;
  - the grant's reason sent and then cleared, and a revoke sending no reason even with text left in the form;
  - revoke and see the account marked Revoked;
  - an unknown email refused with the server's message;
  - both changes in the audit log.

**Docs:** `ARCHITECTURE.md` gets a "Roles and audit log (ticket #18)" section.

## How to test

1. Automated: `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`. All pass.
2. Manual, against the emulators, once URJA-App#136 is merged or checked out:
   - Start the Auth and Functions emulators from URJA Users, and make an owner with `functions/scripts/bootstrap-owner.mjs`.
   - Point the Admin app at them (README "Sign-in setup").
   - Sign in as the owner, open **Roles**, grant a role to another account that has signed in once, then revoke it.
   - Check both entries under **Audit log**, and try each filter.
3. Sign in as an organiser. The Roles section isn't shown, and the server refuses all three callables anyway.

## Acceptance criteria

- [x] **Only an owner sees these screens, and the server rejects non-owners.** Met.
  - The Roles section is owner-only in `visibleSections` (unchanged), and `AuthGate` builds the store only for owners.
  - `RolesScreen` itself refuses a non-owner session.
  - All three callables check `requireRole(request, "owner")` on the server (#95, #136); `listAdminUsers` has a server test for a refused scorer and a refused signed-out caller.
- [x] **Every grant or revoke appears in the audit log.** Met.
  - The server writes the audit entry in the same transaction as the change (#95).
  - After every confirmed change the screen reloads the first audit page.
  - Covered by `storeConfirmsOnlyAfterTheServerThenReloadsBothLists` and the UI test.
- Scope: "Role changes take effect after the affected user's token refresh; the UI says so." Met: the banner above the form and the confirmation line both say so.

## Deviations / decisions (made without the Manager)

1. **Added a backend callable, URJA-App#136 (`listAdminUsers`).** #95 shipped no way to read `adminUsers`, and the rules deny all client access, so the admin list couldn't be built without it. It is owner only, returns revoked accounts too, and has its own test. This PR depended on it; #136 is now merged.
2. **Audit filters run on the client, over the pages loaded so far.** Server-side filters would need composite Firestore indexes (`actorEmail` + `at`, `action` + `at`), and this repo has no index deploy set up. The screen says the filter only covers the loaded entries and offers **Load older entries**. If the log grows large, add server filters to `getAuditLog`.
3. **Date filter is presets** (all, today, last 7 days, last 30 days) rather than a date picker. Compose Multiplatform has no shared date picker that suits all three platforms yet, and presets cover reviewing recent changes.
4. **Action filter lists only actions seen in the loaded entries.** The callable names aren't a fixed list.
5. **Platform plumbing:** `App` gained a `platform` parameter. Android and Desktop get the right value by default; iOS passes it in `MainViewController`. No Swift change was needed.
6. **Shared `AdminCallError`** instead of a roles-only error enum, so later admin features reuse one mapping. Match fixtures and updates keep their own enums (unchanged).
7. **Dialogs close when the call (and its reload) returns**, not from a "sending went false" effect. The UI test found that a fast answer can skip the in-flight state between frames and leave the dialog open. `MatchPanel` (#7) uses the effect pattern and could hit the same thing; not changed here.

## Open questions

- Should the audit log be filtered on the server (needs Firestore indexes) before the fest, when it will hold thousands of score updates?
- Spec §11 Q15 (a visible score-submission history for R1) is still open. This screen shows `publishMatchUpdate` entries only if that callable starts writing audit entries, which it doesn't today.
- iOS: not built or run (no Mac here).

## Review fixes (after Manager review of PR #27)

- **Revoke no longer sends the grant form's reason.** Before, a reason typed for a grant was also recorded in the audit log for the next revoke. Revokes now send none, and the reason is cleared after a confirmed change. A revoke reason would need a reason field in the confirmation dialog; that's a follow-up if wanted.
- **The reload after a change always runs.** `refreshUsers`/`refreshAudit` drop out when a load is already running, so a refresh or "Load older entries" started before the change could hide it. `setRole` now waits for any running load, then reloads both lists.
- **Dialogs can't be confirmed twice.** They were unlocked between the server's answer and the end of the reload.
- **"Today" follows the clock.** The audit filter is no longer remembered with the load time.
- Not changed: the person filter matches the actor (email or uid), not the account that was changed. Leaving the screen mid-request cancels the reload, and the list refreshes on the next manual refresh.

