# DOCTOR APPOINTMENT — Chat Work Memory

**Updated:** 5 December 2026  
**Repository:** `aisree12/DOCTOR-VISIT`  
**Branch:** `main` (verify before future writes)  
**Official app name:** DOCTOR APPOINTMENT (singular)  
**Developer:** SVANAM SOFTS  
**Android package:** `com.aistudio.doctorvisit.vjpkqr`  
**Primary PWA domain previously used:** `https://doctor-appointments-pwa.pages.dev`  
**Hospital API previously used:** `https://doctor-appointment-hospital-api.ezygames1234.workers.dev`

> This is a continuity and handover record assembled from the accessible project memory and recent chat context. It is not a verbatim export of every conversation message. Treat dated build/deployment statuses as historical snapshots and re-check live GitHub Actions and Cloudflare before relying on them.

## 1. Product direction and owner requirements

- The official product name is **DOCTOR APPOINTMENT** (singular). Use this exact name in Android, PWA, patient pages, clinic/admin screens, branding, documentation and future references.
- Developer credit: **SVANAM SOFTS**.
- The user is a beginner and prefers the assistant to inspect and update GitHub directly rather than asking them to write code or perform unnecessary technical steps.
- Prefer free-tier infrastructure. Do not activate paid services without explicit approval.
- Build one common Android APK that can be configured independently by each hospital.
- Each hospital has its own Cloudflare account, dedicated Worker API, D1 database, Google OAuth client and Google Drive connection.
- Staff devices belonging to one hospital connect to that hospital's Worker/database and synchronize. Hospital data must remain isolated.
- First launch asks for the hospital's HTTPS Worker API address, validates it and saves it on the device. Do not bake one clinic's private Worker URL or credentials into the common APK.
- Clinic registration requires a one-time invitation code issued by the app owner/backend bootstrap process.
- Clinic staff do not need Google sign-in. Google OAuth is for the hospital owner's Google Drive backup integration.
- Never describe a debug APK as the final production APK.
- Preserve existing clinic/patient data. Do not clear app storage, delete records, or ask for uninstall without explaining backup and signing/upgrade implications.

## 2. First-time clinic setup — invitation code (important)

The first-time clinic onboarding flow uses a **one-time Clinic Invitation Code**. This is separate from staff password recovery.

Historical setup process recalled from the 3 December 2026 work:
1. The app owner opens the private **Owner Setup** page for the backend.
2. The owner enters the secret configured as `BOOTSTRAP_SETUP_SECRET`.
3. The owner selects **Generate Invitation Code**.
4. The page generates and displays a one-time invitation code.
5. The owner copies and shares that invitation code privately with the clinic administrator.
6. During first-time clinic registration/claim, the administrator enters the invitation code to claim and initialize the clinic.

Important distinctions:
- `BOOTSTRAP_SETUP_SECRET` is the private owner/bootstrap secret. It is **not** the invitation code.
- The actual historical invitation code and exact Owner Setup page URL were not available in the accessible chat context when this memory was updated. Do not invent either. Inspect the current repository/backend deployment and its documentation to recover the exact route/process.
- The invitation-code workflow must remain available for clinic onboarding even if staff password-reset features are removed or changed.
- Do not commit bootstrap secrets, invitation codes, passwords, signing keys, OAuth secrets, refresh tokens or other credentials into Git or this memory file.

## 3. Staff password reset — different workflow

- A separate staff password-reset feature used a temporary reset code, historically described as administrator-issued and valid for 15 minutes for a selected staff username.
- The reset code was used only after the staff member selected **Forgot / Reset Password**.
- In the 5 December work, the user requested removal of the staff reset-code UI/API workflow. The assistant's previous task context says removal was attempted on `main` and `deploy/hospital-api`; verify current source and deployed behavior before claiming complete.
- Removing the staff reset workflow must **not** remove the one-time Clinic Invitation Code / first-time clinic claim workflow described in Section 2.

## 4. Important application behavior and user requirements

- Doctor status indicators: **In Chamber** (dark green), **Delayed** (dark orange), **Out of Station** (dark red), with clear/high-visibility emphasis.
- Use the current India-local operating date; never hard-code a demo date.
- Doctor dashboard date ranges use calendar date pickers and a **Use Today** action.
- Doctor's future availability/date/location/schedule updates must persist after closing and reopening the app. On 5 December, the user explicitly confirmed that the future-date saving issue was done; do not reopen it as unfinished unless new evidence appears.
- Patient booking must be blocked when the hospital is Closed or the doctor is Out of Town/on leave/holiday, and must reopen automatically when a valid future availability date takes effect. Keep doctor and hospital status visible on the patient booking page.
- Patient booking should not be made dependent on chamber/consultation confirmation where that was removed by the agreed product flow.
- A five-day booking window was requested across PWA, Android and backend in the 5 December work; verify the current source and deployed behavior.
- Doctor and receptionist updates should synchronize.
- UPI QR should open an available UPI payment app chooser. Avoid confusing “Payment Pending” status; receptionist verifies payment when the patient arrives. Cash is supported.
- A patient who missed their queue and returns should receive priority accommodation without interrupting an active consultation; preserve the original token and record an audit event.
- Daily register PDF should omit arrival time, consultation start and status; include place and full mobile number.
- The user requested future doctor appointment dates, location and schedule updates to persist in the app after closing/reopening.
- Clinic staff should not need Google sign-in.
- User recently asked for Android settings updates and cosmetic refinements; check the latest chat/task notes and Git diff before changing these again.

## 5. Queue, register and payment behavior

- Queue ordering and patient return/hold behavior must be consistent between doctor and receptionist screens.
- If a patient is marked absent and later returns, receptionist should be able to mark the patient returned; doctor view should update, and vice versa.
- Returned/priority patients should be placed ahead of ordinary waiting patients without interrupting the active consultation.
- Original token remains unchanged.
- Audit event should be recorded.
- Daily register should be generated as an A4 landscape PDF and remain printable/shareable.
- Register content preference: omit arrival time, consultation start time and status; include location/place and full mobile number.
- UPI and cash collection should be represented accurately; receptionist verifies UPI payment on arrival.

## 6. Multi-hospital deployment model

Each hospital requires its own:
1. Cloudflare account and dedicated Worker.
2. D1 database with required migrations applied.
3. Worker environment/secrets, including its own Google OAuth client ID/secret, redirect URI, session signing secret and Drive token encryption key.
4. Google OAuth consent/client configuration and its own Google Drive connection.
5. Owner bootstrap/invitation setup for that hospital.

- The Android APK cannot create Cloudflare resources inside a hospital owner's account automatically. The hospital owner must authorize/configure their resources.
- The common APK must never be compiled with one hospital's private Worker URL or credentials.
- Deployment guide previously identified: `docs/MULTI_HOSPITAL_CLOUDFLARE_SETUP.md`.
- Verify guide and current backend code before provisioning another clinic.

## 7. Previous implementation and verification snapshots

### 3 December 2026 handover snapshot
The earlier project memory recorded:
- Source commit at that time: `6433b7cb35ea98ca9ead451cb1873a007da59637`.
- Central hospital Worker URL removed from common APK build workflow.
- First-launch server setup starts with a blank Worker address field.
- Setup checks Worker health response, including `singleHospitalMode: true`, and security/bootstrap readiness; shared Workers are rejected.
- Backend tests covered the dedicated-hospital health flag and separate Workers with different Google OAuth clients, callback URIs, Drive token stores and OAuth state isolation.
- Multi-hospital setup guide updated with per-hospital OAuth configuration and callback instructions.
- Historical CI run `47051056250`: Android unit tests and backend/PWA tests passed; Cloudflare deployment reported successful.
- Historical APK workflow run `47051056208`: debug APK job succeeded; permanent-key release job was skipped because GitHub Actions signing secrets were not configured.
- Historical debug APK was explicitly **not** a final permanent-key production release.

### 5 December 2026 work snapshot
Recent chat context records:
- User requested a correction for doctor future appointment dates/location/schedule not persisting after closing and reopening the app. User later confirmed the saving issue was done.
- User requested additional Settings changes.
- Work was underway on the doctor appointment PWA/backend and Android app.
- Prior assistant context says changes were attempted on `main` and `deploy/hospital-api`:
  - remove staff password-reset code UI/API routes;
  - keep patient booking independent of chamber/consultation confirmation;
  - block booking for Hospital Closed, doctor Out of Town, leave/holiday;
  - five-day booking window in PWA, Android and backend.
- PWA/backend deployments were reported successful and backend tests passed in the prior conversation, but re-check live deployment and current code before treating this as final.
- APK build and final Android CI were still running at the last known check:
  - APK workflow run `47546046411`
  - CI workflow run `47546046427`
- Do not assume either run passed. Re-check GitHub Actions.
- User asked for installation from `C:\Users\Administrator\Desktop\app-debug.apk` using platform-tools in `C:\Users\Administrator\Downloads\platform-tools`.
- User also asked for a server link. Confirm which current deployed URL is intended before providing it; previously used PWA URL and Worker URL are recorded at the top but must be verified as current.

## 8. APK signing and release safety

The 3 December handover recorded:
- A permanent upload keystore and private backup archive had been prepared.
- The backup archive was named `DOCTOR-APPOINTMENT-SIGNING-KEY-BACKUP.zip`.
- Required GitHub Actions repository secrets:
  - `ANDROID_KEYSTORE_BASE64`
  - `ANDROID_KEYSTORE_PASSWORD`
  - `ANDROID_KEY_PASSWORD`
- These secrets must be added in GitHub repository Settings → Secrets and variables → Actions. Do not claim they are configured unless verified.
- Signing alias recorded in Gradle configuration: `upload`.
- Do not expose passwords, keystore bytes or private signing material.
- After signing secrets are configured, run the permanent-key release workflow and verify the APK signer certificate SHA-256 before calling it the final release.
- A debug-signed APK is not the final production APK.
- Previous memory said connected GitHub actions could not create repository Actions secrets or dispatch the manual workflow; re-check available capabilities before repeating that limitation.

## 9. Remaining engineering checks

Before declaring production complete:
1. Inspect latest commit on `main` and any deployment branches.
2. Inspect newest CI/deploy and APK workflow runs; verify each job and artifact separately.
3. For failures, inspect the exact failed job/log, fix root cause and commit.
4. Confirm Android compilation and APK artifact correspond to the latest source commit.
5. Confirm backend tests pass with all required D1 migrations applied.
6. Confirm Cloudflare deployment and D1 migration succeeded before saying a feature is live.
7. Audit Android local persistence (SharedPreferences, DataStore, files, caches, pending uploads, credentials, queue logs, PDFs and receipts) for hospital-specific partitioning. Preserve existing user data.
8. Audit every API client/direct network call to ensure all requests use the selected Worker URL; no hidden central endpoint fallback.
9. Recheck PDF/receipt storage paths and FileProvider paths for hospital-specific partitioning.
10. Review PWA browser storage and booking/QR links to confirm they remain scoped to the selected Worker.
11. Review per-hospital deployment guide: migrations, Worker variables, secrets, OAuth callback, allowed origins and app base URL.
12. Test booking closure/reopening for hospital closure, doctor out-of-town and future availability.
13. Test persistence by saving future dates/location/schedule, force-closing/reopening Android and verifying the saved values remain.
14. Test the invitation-code clinic claim flow independently from staff password-reset behavior.
15. Perform two-hospital isolation testing using separate Workers and separate Drive accounts before claiming full end-to-end isolation.
16. Build permanent-key signed APK/AAB and verify signer certificate SHA-256.
17. Update this memory file after every meaningful requirement change, fix, deployment, test result or release.

## 10. Safety, privacy and continuity rules

- Never commit credentials, bootstrap secrets, invitation codes, signing-key material, OAuth secrets or refresh tokens.
- Never put the actual `BOOTSTRAP_SETUP_SECRET` or a live one-time clinic invitation code in this memory file.
- Do not delete or clear existing clinic data to solve setup issues.
- Do not ask the user to uninstall an existing app unless data is safely backed up and signing/upgrade implications are explained.
- Do not claim a deployment, test, APK build or feature is successful without checking the relevant evidence.
- Distinguish historical status from current status.
- Keep clinic invitation/onboarding distinct from staff password reset.
- Continue implementation directly in `aisree12/DOCTOR-VISIT`, branch `main`, wherever supported; inspect branch heads before writing.
- The user prefers direct progress and simple install instructions, not lengthy instructions requiring them to edit source code.

---

## 11. Memory update log

- **3 December 2026:** Earlier handover memory captured multi-hospital architecture, app behavior, release-signing requirements and remaining checks.
- **5 December 2026:** Added first-time clinic invitation-code generation flow; clarified that `BOOTSTRAP_SETUP_SECRET` is not the invitation code; distinguished clinic invitation from the staff reset code; added the user's confirmation that future-date persistence was fixed; recorded the latest known CI/APK run IDs and pending verification tasks.

**Update this file whenever subsequent work changes requirements or verifies a new implementation/deployment/build state.**

## 12. Licensed edition integration work — 6 December 2026

This section records the current continuation state. It supplements earlier sections; where older notes conflict with the licensed-edition plan below, the newer dated decision is the current direction.

### Current branch and release boundary
- Active working branch: `integration/licensed-edition-review`.
- Do not assume `main`, `feature/licensed-edition`, `deploy/hospital-api`, and the integration branch are synchronized. They have diverged; inspect branch comparisons and commit histories before merging or building a release.
- A backup branch exists: `backup/stable-pre-licensing-2026-12-06`.
- Preserve the original app/APK and its application ID. The licensed edition must use its own application ID and install side-by-side.
- No production licensing deployment, production D1 migration, merge to `main`, or final APK has been authorized/completed. Keep work staging-only until all checks pass and the user explicitly approves final release.

### Licensed edition requirements
- The official app name remains **DOCTOR APPOINTMENT** (singular).
- The new licensed edition must retain existing app functionality and UI while adding central clinic licensing.
- Each newly registered clinic receives a 90-day trial beginning at successful clinic registration, not APK download or installation.
- License expiry must be server-authoritative using UTC server timestamps; never trust the device clock for entitlement decisions.
- Trial reminders are planned at 15, 7 and 3 days before expiry. Android WorkManager refreshes license status from the server before showing a reminder; notification delivery still needs real-device testing and depends on Android permission/battery settings.
- On expiry, block bookings and clinic operations while preserving read-only viewing/export.
- Owner can manually extend a purchaser's license by 7/15/30/60 days, with an audit reason/action. No payment gateway is required for the initial edition.
- Android and patient PWA must share the same server-authoritative license status.
- Fail closed for booking/write operations if the licensing service is unavailable.
- Avoid orphan clinic/license registrations when central registration fails; inspect and test compensation/retry behavior.
- Owner directory must support search by Clinic ID, clinic/business name and mobile number, and display clinic name, mobile and location.
- Never put owner API tokens, issuer secrets, owner keys, signing secrets or any credentials in source code, APKs or this memory file.

### Licensing infrastructure — staging only
- Central licensing staging Worker: `https://svanamsofts-clinic-licensing-staging.ezygames1234.workers.dev`
- Staging owner console: `https://svanamsofts-clinic-licensing-staging.ezygames1234.workers.dev/owner`
- Hospital staging Worker: `https://doctor-appointments-api-licensed-staging.ezygames1234.workers.dev`
- Hospital staging D1: `doctor-appointment-licensed-staging`
- Central licensing staging D1: `svanamsofts-clinic-licenses-staging`
- Existing staging secrets were previously configured in GitHub Actions/Cloudflare. Do not reveal or copy their values.
- Central licensing migration `backend/licensing/migrations/0003_clinic_customer_details.sql` adds `clinic_name`, `contact_number`, and `location`. At the last verified handover, this migration had **not** been applied to central staging D1, and the latest central licensing Worker/admin dashboard changes had **not** been deployed to staging.
- The central staging deployment workflow `.github/workflows/deploy-licensing-staging.yml` is manual and requires the exact input `DEPLOY_STAGING_ONLY`. The user previously approved staging-only deployment using that exact value. Do not bypass the manual gate or deploy to production.
- Available GitHub connector actions were inspected on 6 December and did not expose workflow dispatch; GitHub fetch is GET-only. If this remains true, do not attempt an unauthorized workaround. Tell the user only if this becomes the actual blocker.
- Production hospital API remains unchanged.

### Key implementation commits on integration branch
- `b2da1542947116dcea31c833bbc5ca419d0df338` — cancel trial reminder work when switching clinics or signing out; included in a successful integration run.
- `5b4eaf3af774ddb063ec2c690de3b51e1f6d53ab` — add Android unit tests to licensed integration verification.
- `7da51875a3a2c636c5da281438e6b6fce98c03a0` — make demo repository date injectable for deterministic tests.
- `2742cc5d59a41e9041728bbbfc285c2d151e243e` — set the clinic logic tests to a fixed weekday date.
- These commits are on the integration work stream; verify branch head before assuming all commits are present.

### Android integration verification and test diagnosis
- Run `47625425254` completed successfully before the Android unit-test stage was added. It verified hospital API tests, patient PWA tests, central licensing tests, staging workflow YAML validation and Android Kotlin compilation.
- Run `47625710383` failed after Android unit tests were added: hospital API, patient PWA, central licensing and staging workflow YAML checks passed; Android unit tests reported 7 failures and Android compilation was skipped.
- The integration workflow was then updated to upload `app/build/reports/tests/testDebugUnitTest/` as artifact `licensed-integration-android-test-reports` for diagnosis.
- Run `47627654209` failed. Its Android test report artifact was downloaded and inspected. A confirmed source of nondeterminism was that tests constructed `DemoClinicRepository()` using the real current date; on 6 December 2026 (Sunday), the Sunday closure rule could reject ordinary booking tests.
- Fix committed: `DemoClinicRepository` now accepts optional `initialDateIso`; tests construct it with `2026-12-07` (weekday). This is a test determinism fix; it does not disable Sunday closure in the actual app.
- Follow-up runs were triggered by the two commits:
  - `47628104096` for repository date injection.
  - `47628108206` for fixed weekday test construction.
- At the time of the last check, run `47628104096` was in progress and `47628108206` was queued. Recheck both run results, retrieve the new reports if failures remain, and do not assume the seven failures are all fixed.
- The earlier broad summary naming particular failure categories was not proven by the test report. Use actual failing test names and assertion stack traces before diagnosing further.

### Trial reminder implementation to re-verify
- WorkManager dependency version recorded: `2.10.1`.
- Added `TrialReminderWorker.kt` and `TrialReminderScheduler.kt`.
- Reminder scheduling is based on server `expiresAt` and `serverTime`; worker refreshes `/api/license/status` before notifying.
- Session token is read from encrypted `StaffSessionVault`; do not put tokens in WorkManager input data.
- Reminder work is cancelled when changing clinic or logging out.
- Staff session lifetime was increased to 100 days to support reminders; server must continue to enforce token expiry/revocation. Security review is required before release.
- Verify reminder rescheduling, cancellation on non-TRIAL status, clinic switching, sign-out, server outage, stale session, Android 13+ notification permission, and device battery restrictions.

### Current next steps — perform in order
1. Recheck runs `47628104096` and `47628108206`; inspect every failed test report and stack trace if either fails.
2. Fix root causes in implementation, not by weakening/deleting tests. Rerun the complete integration workflow after each meaningful fix.
3. Confirm Android compilation succeeds after unit tests.
4. Verify the central staging Worker/admin console and apply migration 0003 to **staging only** through the approved workflow. Test owner search by clinic ID, name and mobile; verify extension audit trail and server-authoritative expiry.
5. Re-test hospital staging and patient PWA against the same clinic license state.
6. Review registration failure compensation/retry, fail-closed behavior, expired read-only mode, UTC boundaries and owner authorization.
7. Reconcile integration and release branches safely; do not blindly merge the diverged feature branch.
8. Verify the permanent signing keystore/fingerprint and configure the release workflow to build the current verified integration source, not stale `feature/licensed-edition`.
9. Only after staging checks pass and the user explicitly approves, build one final signed APK. Verify its package ID, signer SHA-256 and artifact commit. Do not deploy production without separate explicit approval.

### Continuity and update policy
- Treat this file as the canonical project handover log for future ChatGPT work on this repository.
- **After every meaningful move** (requirement decision, source edit, commit, test run, diagnosis, deployment, migration, branch operation, APK build or release), append a dated entry here with: what changed, branch, commit SHA, workflow/run URL and result, any unresolved blocker, and the exact next step.
- Update status only from verified GitHub/Cloudflare evidence. Label old results as historical; never silently carry a previous green result forward.
- Before each work session, read this file and inspect current branch heads and live Actions runs. Continue from the recorded next step; do not make the user repeat known requirements or ask them to run commands/workflows unnecessarily.
- Keep a short top-level "Current status" summary synchronized with the detailed log when the project reaches a major milestone.



### 6 December 2026 — Android test root-cause follow-up
- Rechecked integration run [47628108206](https://github.com/aisree12/DOCTOR-VISIT/actions/runs/47628108206): backend/PWA/licensing/staging-YAML checks passed; Android tests ran 23 cases with 1 failure; compile was skipped after test failure. The failing assertion was `DoctorVisitLogicTest` at line 125 in the chamber-pause booking test.
- Root cause confirmed from source: `DemoClinicRepository` accepted an injected `initialDateIso`, but `dateIsoOffset(2)` still calculated future doctor overrides from the machine's real date. With the fixed test date 2026-12-07, the seeded 2026-12-08 booking was incorrectly marked OUT_OF_STATION because the actual runner date was 2026-12-06.
- Fixed `dateIsoOffset` to derive offsets from `todayIso` using `LocalDate.parse(todayIso).plusDays(...)`, keeping test/demo future overrides aligned with the injected clinic date. Production date behavior still follows the current date when no injection is supplied.
- Commit: `f6f0030d0e98e021b4a9c47d6fb7357af6080738` on `integration/licensed-edition-review`.
- Next: inspect the push-triggered integration run; if green, proceed to staging deployment/migration checks and remaining licensing security/behavior verification. No final APK or production deployment.


### 6 December 2026 — deterministic Android test fix verified; staging deployment running
- Integration verification run [47628617683](https://github.com/aisree12/DOCTOR-VISIT/actions/runs/47628617683) completed with **success** on `integration/licensed-edition-review`, commit `f6f0030d0e98e021b4a9c47d6fb7357af6080738`. The `backend-tests` job passed, confirming the previously failing Android logic test is now green along with the integration checks in that workflow.
- A separate staging deployment workflow run [47628841251](https://github.com/aisree12/DOCTOR-VISIT/actions/runs/47628841251) appeared on `main` and was **in progress** at the time of this update. Its job was `deploy-hospital-staging`; job logs were not yet available from GitHub while it was running. This is staging only; no production deployment is indicated.
- No APK has been built and no production deployment has been performed.
- Next: recheck run 47628841251 and inspect its job logs/result. If it succeeds, verify the deployed staging endpoint and database migration state; then continue central licensing staging deployment/migration and owner-console checks. Do not mark any feature live until verified.


### 6 December 2026 — hospital staging deployment verified; staging-log token redaction added
- Hospital staging deployment run [47628841251](https://github.com/aisree12/DOCTOR-VISIT/actions/runs/47628841251) completed **successfully**. It checked/applied hospital D1 migrations (Wrangler reported no pending migrations), deployed `doctor-appointments-api-licensed-staging`, configured its staging-only secrets, and verified the Worker health endpoint.
- Live staging smoke test registered a synthetic clinic through the hospital Worker. The central licensing staging service returned an authoritative 90-day `TRIAL`; a direct central status lookup matched the hospital clinic ID. The patient public directory returned HTTP 200 (20 hospitals and 20 doctors). All 25 hospital Worker tests passed, including fail-closed booking, expired-license read-only behavior, registration and multi-hospital isolation checks. Production was not touched.
- The smoke-test log printed the synthetic registration response including its temporary staff session token. This was a test-only clinic/session, not a purchaser credential. To prevent recurrence, committed a workflow change on `main`: `91c6d9224cb42a39f89914e3bfbf9f7d362e375a`, changing the staging diagnostic to redact the token before logging. Existing historical run logs remain unchanged; do not expose or reuse that token.
- Confirmed central licensing files `worker.mjs`, `admin.mjs`, and migration `0003_clinic_customer_details.sql` have identical blob SHAs on `feature/licensed-edition` and `integration/licensed-edition-review`. The manual central licensing staging workflow checks out `feature/licensed-edition`, so its checked-out licensing implementation contains the clinic metadata search/display changes and migration 0003.
- Remaining blocker: central licensing staging deployment workflow `.github/workflows/deploy-licensing-staging.yml` is `workflow_dispatch` only and requires `DEPLOY_STAGING_ONLY`. The available GitHub connector exposes GET/fetch and rerun actions but no workflow-dispatch action. The user's prior staging-only approval is recorded; the workflow still needs its manual dispatch through GitHub Actions before the central owner console and migration 0003 can be verified. No production deployment and no final APK.
- Next: user must trigger the central licensing staging workflow from GitHub Actions with the exact input `DEPLOY_STAGING_ONLY`. After it completes, verify owner login, clinic directory search by ID/name/mobile, name/mobile/location display, license extensions and audit trail. Then continue Android/security/device checks and release-branch reconciliation.


### 6 December 2026 — central licensing staging deployment green
- User confirmed the manual staging dispatch was run. Central licensing deployment run [47629073427](https://github.com/aisree12/DOCTOR-VISIT/actions/runs/47629073427) completed **successfully** on `main` at commit `91c6d9224cb42a39f89914e3bfbf9f7d362e375a`.
- Central licensing backend tests passed, including 90-day trial validation, owner extensions (7/15/30/60 days), audit history, owner authentication, secure session handling, CSRF/cross-origin protection, and login rate limiting.
- Wrangler applied remote D1 migration `0003_clinic_customer_details.sql` successfully to isolated `svanamsofts-clinic-licenses-staging`; this adds clinic name, contact number and location. Worker `svanamsofts-clinic-licensing-staging` deployed at `https://svanamsofts-clinic-licensing-staging.ezygames1234.workers.dev`, and `/health` returned `{"service":"svanamsofts-clinic-licensing","ok":true}`.
- The main-branch CI run [47628973744](https://github.com/aisree12/DOCTOR-VISIT/actions/runs/47628973744) also completed successfully; Android and backend test jobs passed. PWA and production deploy jobs were skipped. The central licensing deployment was staging-only.
- The owner console route is `/owner`. Its actual authenticated sign-in and clinic directory operations still need an end-to-end test using the private owner key; this credential cannot be read back from GitHub secrets or exposed in logs. Do not claim owner login/extension UI was live-tested yet.
- Next: inspect staging owner route and perform authenticated directory/search/extension test if owner credential is available; otherwise request the owner key only when needed, never ask the user to paste it in chat. Then complete integration Android checks, review trial reminder and staff session security, reconcile APK build workflow/branch divergence, and defer final APK until all checks are complete and user approves. No production deployment or APK build.


### 6 December 2026 — reversible diagnostic clinic visibility cleanup
- On `integration/licensed-edition-review`, owner clinic directory API now excludes IDs beginning `hosp_diag_` by default. Owners can explicitly include these records with the authenticated `includeDiagnostics=true` query parameter.
- Owner console adds a “Show diagnostic test records” checkbox to toggle that query parameter. This is a visibility filter only: no clinic license rows or audit history are deleted or modified.
- Worker change commit: `ab04d668b2f07928cd923ecd80e9c9b6507b50ea`; dashboard change commit: `f69dccb8cf1a2cd87ef7d20f63af71c750347d08`.
- Integration verification workflow run [47630643329](https://github.com/aisree12/DOCTOR-VISIT/actions/runs/47630643329) was queued for the dashboard commit. Its result must be checked before calling the change tested.
- This is not yet deployed to staging: the central staging deployment workflow is a manual gate and must only be run with the exact `DEPLOY_STAGING_ONLY` input. Production remains untouched.
