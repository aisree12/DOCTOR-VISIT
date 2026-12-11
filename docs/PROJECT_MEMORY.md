# DOCTOR APPOINTMENT — Project Memory & Handover

_Last updated: 2026-12-06 (Asia/Kolkata)_

This document is the durable project handover for the licensed-edition work. Read it before making further changes so work can continue without repeating steps or accidentally changing the live app.

## 1. Product and repository

- Official app name: **DOCTOR APPOINTMENT** (singular). Do not brand it as “DOCTOR VISIT” or “DOCTOR APPOINTMENTS”.
- Developer credit: **SVANAM SOFTS**, Vijayapura; phone **6360953674**.
- Main repository: [aisree12/DOCTOR-VISIT](https://github.com/aisree12/DOCTOR-VISIT).
- The repository's historical name/description may say “DOCTOR-VISIT”; the app's user-facing name must remain DOCTOR APPOINTMENT.
- User is a complete beginner and wants implementation and GitHub Actions work handled directly where possible, with simple progress explanations. Avoid asking them to type code or repeat completed setup steps.
- User strongly prefers free/no-cost infrastructure and GitHub Actions builds; do not require a local Android build.

## 2. Non-negotiable safety and release rules

1. Preserve the existing production app and its current behaviour. Do not overwrite, replace, or uninstall its release.
2. Build the licensed edition as a **separate APK** with a unique application ID so both editions can be installed side-by-side.
3. Keep the licensed edition's existing app functionality and design: clinic registration, languages, appointments/bookings, queue, UPI/payments, daily register PDF/printing, patient PWA, QR, notifications, and existing clinic workflows.
4. Do not deploy licensing enforcement to production, change the live hospital Worker, run migrations against production databases, or alter production Pages/Workers unless the user explicitly approves after staging validation.
5. Never put secret values in source, logs, documentation, chat, or commits. Record secret *names* only.
6. Do not generate another APK while staging and end-to-end licence validation remain incomplete. User has already received multiple APKs and wants one final verified licensed APK, not trial/test APK repetitions.
7. No production rollout without explicit approval.

## 3. Backup, branches, and APK baseline

Repository branches and purpose:

- `backup/stable-pre-licensing-2026-12-06` — preserved pre-licensing baseline.
- `feature/licensed-edition` — central licensing service and licensed Android edition/build work.
- `feature/licensed-hospital-api` — earlier hospital API licensing work.
- `integration/licensed-edition-review` — integrated hospital API + central licensing enforcement and tests.
- `deploy/hospital-api` — existing live hospital API; **do not modify or deploy** as part of staging.
- `main` — original app/PWA line plus staging workflow files and the health-check retry fix. Do not merge the integration branch into main as a shortcut.

Licensed Android application ID: `com.svanamsofts.doctorappointment.licensed`.

Original production APK baseline (keep unchanged):
- GitHub Actions run #171, run ID `47552919514`.
- Artifact ID `15946727500`, artifact name `DOCTOR-APPOINTMENT-PRODUCTION-APK`.
- SHA-256: `68dcfafa2a37ad6e051cc17a9a790d551d9d2e0abd42406fb42ca1da4e1ca4c1`.
- Size: approximately 14.4 MB; signed with the permanent production key.

A separate signed licensed APK workflow was made to pass after fixing its signature-verification script. That does **not** mean the full licensing backend is production-ready. Do not treat a successful APK compilation as proof that the licence lifecycle works.

## 4. Required licence product behaviour

- Each newly registered clinic receives a **90-day trial**.
- Trial starts when clinic registration is successfully completed, not when the APK is downloaded or installed.
- Expiry is authoritative on the server using UTC; never rely on the phone's local clock.
- Notify/remind the clinic at 15, 7, and 3 days before expiry.
- On expiry, prevent new patient bookings and clinic operational writes. Retain read-only viewing and export where specified.
- Paid activation is initially manual; no payment gateway is required now.
- Owner can remotely extend a clinic by 7, 15, 30, or 60 days, record paid activation, and audit each owner action with reason.
- Licence status must be shared consistently by Android and patient PWA.
- If the licensing service cannot be verified, fail closed for bookings and writes; do not silently allow unlicensed operations.
- Avoid orphaned licence records when clinic registration fails.
- Existing clinic operations and UI should otherwise remain intact.

## 5. Central licensing service already implemented

On `feature/licensed-edition`:

- `backend/licensing/worker.mjs`
- `backend/licensing/admin.mjs`
- D1 migrations:
  - `backend/licensing/migrations/0001_licenses.sql`
  - `backend/licensing/migrations/0002_owner_login_attempts.sql`

Implemented service capabilities include:
- `GET /health`
- `POST /v1/internal/clinics/register` using issuer-secret authentication; idempotent 90-day trial creation.
- `GET /v1/internal/clinics/{id}/status` using issuer-secret authentication.
- Owner-authenticated status, directory, and audit APIs.
- Owner extension options 7/15/30/60 days and paid activation with audit trail.
- HMAC-SHA256 8-hour owner cookie, CSRF/same-origin checks, CSP/no-store protections, and rate limiting.
- Owner dashboard does not embed the owner token in browser JavaScript or browser storage.

Central licensing staging resources have already been created/deployed once:
- D1 database: `svanamsofts-clinic-licenses-staging`.
- Worker: `svanamsofts-clinic-licensing-staging`.
- Expected health URL: `https://svanamsofts-clinic-licensing-staging.ezygames1234.workers.dev/health`.
- A previous deploy returned Worker version ID `69304e01-496b-490d-9d0e-11127ce53426`.
- Treat this as staging only. It is not production.

## 6. Hospital API integration already implemented

On `integration/licensed-edition-review`:

- `backend/src/worker.mjs` calls the central licensing service through `LICENSING_SERVICE_URL` and `LICENSE_ISSUER_SECRET`.
- Requires HTTPS for the licensing URL and a sufficiently long issuer secret.
- Validates clinic IDs and confirms the local clinic exists before checking central status.
- Registers a central trial when a local clinic has no central record, then rechecks status.
- Allows active `TRIAL` and `PAID` licences; blocks expired/suspended licences with HTTP 402; unverifiable licensing service returns HTTP 503.
- Public patient booking POST is licence-gated.
- Authenticated staff write methods are licence-gated; reads remain available.
- Includes `GET /api/license/status`.
- Clinic registration can complete locally with `licensePending: true` if the central service is unavailable, but subsequent booking/writes fail closed until verification.
- Bootstrap-admin and patient alert acknowledgement are also protected.
- Logout remains allowed after expiry; read-only access remains available.
- `pwa/index.html` displays licence expired/suspended/unavailable messages and booking payload carries `hospitalId`.
- Tests cover outage fail-closed behaviour, expired booking rejection, read-only access after expiry, blocked writes/bootstrap/alert acknowledgements, and PWA syntax/licence messages.
- `backend/LICENSING-INTEGRATION.md` documents the integration.

The production hospital API URL currently in use is:
`https://doctor-appointment-hospital-api.ezygames1234.workers.dev/`
This is production and must remain unchanged during staging.

## 7. CI and test status

The integrated test workflow is:
`.github/workflows/test-licensed-integration.yml`

It runs hospital backend tests, PWA tests, central licensing tests, staging workflow YAML validation, and Android Gradle unit tests.

Latest recorded integration test run before the staging work:
- Run ID `47571180751`.
- Backend, PWA, licensing, YAML validation, and Android unit-test stages passed.

## 8. Staging workflows and required GitHub environment settings

Two manual workflows are present on `main`:

1. Central Licensing Staging:
   [deploy-licensing-staging.yml](https://github.com/aisree12/DOCTOR-VISIT/actions/workflows/deploy-licensing-staging.yml)
2. Licensed Hospital Staging:
   [deploy-licensed-hospital-staging.yml](https://github.com/aisree12/DOCTOR-VISIT/actions/workflows/deploy-licensed-hospital-staging.yml)

### Central workflow details

- GitHub environment: `licensing-staging`.
- Checks out `feature/licensed-edition`.
- Runs central licensing tests.
- Creates/reuses isolated D1 `svanamsofts-clinic-licenses-staging`.
- Applies only staging migrations.
- Sets staging-only Worker secrets.
- Deploys only `svanamsofts-clinic-licensing-staging`.
- Health-checks `/health`.
- It does not intentionally touch the production Worker or production D1.

The manual input name is **`confirm_staging_deploy`**. Its value must be exactly **`DEPLOY_STAGING_ONLY`**. Selecting the workflow and entering the value in the correct input field is required; otherwise the job-level condition skips the job.

### Licensed hospital workflow details

- GitHub environment: `licensed-hospital-staging`.
- Checks out `integration/licensed-edition-review`.
- Runs hospital backend tests first.
- Requires staging-only secrets:
  - `CLOUDFLARE_API_TOKEN`
  - `CLOUDFLARE_ACCOUNT_ID`
  - `LICENSE_STAGING_SESSION_SIGNING_SECRET`
  - `LICENSE_STAGING_DRIVE_TOKEN_ENCRYPTION_KEY`
  - `LICENSE_STAGING_BOOTSTRAP_SETUP_SECRET`
  - `LICENSING_STAGING_ISSUER_SECRET` (must match the central staging issuer secret)
- Requires variables:
  - `LICENSING_STAGING_URL` (full HTTPS URL of the central staging Worker)
  - `CLOUDFLARE_WORKERS_SUBDOMAIN`
- Checks central staging `/health` before proceeding.
- Creates/reuses isolated D1 `doctor-appointment-licensed-staging`.
- Deploys only `doctor-appointments-api-licensed-staging`.
- Creates a synthetic clinic and verifies the central trial is active with at least 85 days remaining.
- Does not deploy to the live production hospital Worker or production database.

### Environment values already configured by the user

In GitHub environment `licensing-staging`:
- Secrets configured: `LICENSING_STAGING_ISSUER_SECRET`, `LICENSING_STAGING_OWNER_API_TOKEN`.
- Variable configured: `CLOUDFLARE_WORKERS_SUBDOMAIN = ezygames1234`.
- Existing Cloudflare secrets are also present: `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`.
- Never reveal or copy secret values into this file.

The licensed-hospital staging environment must have its own required secrets and variables as listed above. The central issuer secret must be the same value in both staging environments; do not ask the user to paste secret values into chat.

## 9. Latest staging history — verified 2026-12-06

### First recent staging attempt
- Run ID `47575891621`.
- The following all passed: licensing tests, configuration validation, Wrangler installation, Cloudflare access, staging D1 creation/reuse, temporary staging Wrangler config, migrations, staging secrets, and isolated Worker deployment.
- Only the immediate `/health` check failed with HTTP 404.
- The workflow checked the URL almost immediately after deploy. Cloudflare route propagation delay was suspected, but not conclusively proven.

### Health-check retry fix
- Commit: `a9a9410faa2ccc626a011bfb781358f38a674acc`.
- Commit message: “Retry staging health check during Cloudflare propagation”.
- Workflow now tries the health URL up to 12 times, five seconds apart, and checks both HTTP 200 and JSON `"ok":true`.
- Main CI for this commit (run ID `47576243472`) completed successfully.

### Latest manual run
- Run ID `47576323275`, run number 3.
- Workflow completed with conclusion **skipped**; its only job `deploy-staging` was skipped.
- This is not a successful deployment/health validation. The job has a condition requiring input `confirm_staging_deploy == 'DEPLOY_STAGING_ONLY'`. Check that the exact value was entered in that exact input field on the next manual run.

### Current verified state
- Central staging Worker and D1 exist from the earlier deploy.
- The retry fix is committed.
- Central staging health is **not yet confirmed passing**.
- Licensed hospital staging has **not yet been deployed/validated**.
- No new final licensed APK should be produced yet.
- Production remains out of scope and must not be touched.

## 10. Next actions — do these in order

1. Open the Central Licensing Staging workflow link above.
2. Click **Run workflow**, select branch `main`.
3. In the input named `confirm_staging_deploy`, enter exactly `DEPLOY_STAGING_ONLY`.
4. After it completes, inspect the newest workflow run and its job steps/logs. Confirm the health check returns HTTP 200 and JSON containing `"ok":true`.
5. Only after central staging is healthy, configure/verify the `licensed-hospital-staging` GitHub environment settings and run Licensed Hospital Staging with its exact confirmation input (inspect that workflow file for the input name/value).
6. Verify synthetic clinic registration, 90-day trial, status checks, booking gating, expiry/read-only behaviour, owner extension, audit, and PWA consistency against staging.
7. Run the full integration tests again.
8. Only after staging is fully validated, prepare the single final licensed APK build and verify package ID/signature/artifact. Do not replace the original APK.
9. Ask for explicit user approval before any production deployment or production licence enforcement.

## 11. Key links

- Repository: https://github.com/aisree12/DOCTOR-VISIT
- Main CI workflow: https://github.com/aisree12/DOCTOR-VISIT/actions/workflows/ci-deploy.yml
- Integration tests: https://github.com/aisree12/DOCTOR-VISIT/actions/workflows/test-licensed-integration.yml
- Central licensing staging: https://github.com/aisree12/DOCTOR-VISIT/actions/workflows/deploy-licensing-staging.yml
- Licensed hospital staging: https://github.com/aisree12/DOCTOR-VISIT/actions/workflows/deploy-licensed-hospital-staging.yml
- Health-check retry fix: https://github.com/aisree12/DOCTOR-VISIT/commit/a9a9410faa2ccc626a011bfb781358f38a674acc

---

**Working rule for future sessions:** Read this file first, check the newest GitHub Actions runs before reporting progress, preserve the production baseline, and continue from the next unfinished staging validation step. Do not repeat already completed steps or generate trial APKs as substitutes for the final licensed build.


## 12. Payment-gated queue update — working branch, 2026-12-10

Working branch: `feature/payment-gated-booking-calendar`

Initial implementation commits:
- `de568f779b309898b679464bdc29c96a474646e7` — pending queue placeholder and payment-gated queue issuance.
- `c3a258a12d9a9fa0a838d3bb96173cc442b78d1c` — Android queue model supports paused pending-payment bookings.
- `3bc29b4ea0c92d7c51e8982288d8d7942345212d` — Android patient confirmation hides queue number until issued.
- `89e1818acf37ef174257c6361eceab6199f6e9a9` — concise future-availability summary instead of long saved-range listings.
- `ecfdd3e8ed0b821d9540d730c1fa0b37a1b26b86` — backend tests updated for payment-gated online and walk-in queue allocation.
- `7e8b95225495aa4aa20cd409f5e0cac0173dcbda` — PWA pending queue lookup message.

Current intended behavior in this branch:
- New online and receptionist bookings are held with an internal negative queue placeholder and PAUSED status. A positive queue number is not exposed or reserved while payment is pending.
- Staff UPI verification or full cash collection allocates the next positive queue number through the same server-side allocator, with the existing unique key and conflict retry protecting online/walk-in collisions.
- Booking reference stays stable so a patient can continue tracking the same pending booking after payment verification.
- PWA and Android patient confirmation avoid displaying a fake Q-null / Q-0 ticket.
- Doctor future-availability card no longer prints long saved date/range/location lists.

Important limitations / outstanding verification:
- Clinic UPI QR alone cannot confirm money received. A typed UPI reference or screenshot remains PENDING; staff must verify the bank receipt using the authorized payment-verification action. No automatic gateway webhook has been implemented.
- Full online-to-payment and receptionist collection UI workflows still require end-to-end validation. Android local/offline fallback behavior also needs review to ensure it cannot issue a real production queue ticket without server-confirmed payment.
- The availability UI is visually simplified, but the current selection model still needs review before claiming a single contiguous out-of-station period + return-date workflow is fully implemented.
- Verify date-wise appointment counts on the doctor calendar and current-serving live queue behavior before completion.
- No PWA Pages deployment, Worker deployment, production database migration, APK release, or production app replacement has been performed from this branch.
- Run backend and Android CI on a draft PR before merge. Preserve production baseline and do not merge/deploy without explicit approval.



## 13. Session progress and release handoff — 2026-12-10 (latest)

Latest feature branch HEAD at handoff:
- Branch: `feature/payment-gated-booking-calendar`
- HEAD: `d8e424afd5ed368133e53bdf7397b8efdad187ce`
- Latest commit: “Deploy patient PWA to the existing clinic Pages project”.
- Draft PR #3 remains OPEN and UNMERGED: https://github.com/aisree12/DOCTOR-VISIT/pull/3
- PR purpose: payment-gated queue number issuance and related patient/doctor/receptionist UI changes.
- Do not treat PR #3 as merged or production-ready.

### Changes made during this session

1. Payment-gated queue flow on feature branch:
   - New online patient and receptionist bookings stay pending and do not receive a public positive queue number until authorized staff confirms UPI payment or records full cash collection.
   - Both booking types use the same server-side queue allocator after payment; uniqueness/retry behavior protects against duplicate queue numbers.
   - Internal negative placeholders must never be displayed as patient queue numbers.
   - UPI QR display, screenshot, or typed UPI reference is not automatic bank confirmation. Staff must verify receipt against the clinic account; no payment gateway webhook has been established.
2. Android offline/local booking safety:
   - `Stage2ClinicRepository.kt` was changed so offline or unconfigured-server paths cannot issue a local patient-facing queue number.
   - Offline online-patient bookings may be saved only as unconfirmed drafts; receptionist walk-in ticket issuance requires the live clinic server and server-side payment recording.
   - The legacy synchronous local booking entry point now fails rather than minting an offline queue number.
3. Doctor future availability:
   - `DoctorDashboardScreen.kt` was changed from selecting many individual unavailable dates to a single departure date plus return-to-clinic date.
   - Saving creates the out-of-station interval through the day before return and an in-town/available range starting on the return date.
   - This code still requires a clean Android compile and functional validation before it can be marked final.
4. Patient current-serving queue:
   - PWA live queue polling was inspected and is set to refresh periodically (15 seconds).
   - Android live queue behavior was inspected during this session; include it in end-to-end validation before release.
5. Settings shortcut:
   - Inspected Settings-related Android code; no separate “Book Appointment” shortcut was found in the inspected Settings screen. Do not remove the public patient booking page/link.
6. PWA deployment target:
   - Feature-branch workflow references were updated to use the existing Pages project name `doctor-appointments-pwa-bd4`.
   - This is a workflow configuration change only. It does NOT mean the new PWA has been deployed or verified live.

### Latest test/build evidence

- Previously recorded successful CI run #485: https://github.com/aisree12/DOCTOR-VISIT/actions/runs/48583608460
  - Backend tests: success.
  - Android tests: success.
  - Deployment jobs: skipped.
  - This run predates the last Android offline-safety/absence-flow and workflow changes; rerun on the final source before release.
- A later run was started for the signed APK workflow:
  https://github.com/aisree12/DOCTOR-VISIT/actions/runs/48598903837
  - At the last inspection, the permanent-key signed production APK job was still building.
  - Permanent signing key presence check passed.
  - Android unit-test step in that signed build job passed.
  - APK signature verification and artifact upload had not yet completed.
  - A separate debug/common APK artifact was present, but it is NOT the requested final signed production APK and must not be substituted.
- Do not claim the final APK exists until the workflow completes, signature verification passes, and the signed APK artifact is present.
- Preserve the existing package identity and signing certificate. Never replace the permanent signing key or change application ID.

### Critical production API mismatch discovered

- The live Hospital API is deployed from the separate branch `deploy/hospital-api`, not automatically from the feature branch.
- Inspection showed that `deploy/hospital-api` still contains the old booking creation behavior and does not yet contain the payment-gated queue allocation implementation from `feature/payment-gated-booking-calendar`.
- A historical successful API deployment is run `47545806607` (5 Dec 2026). Its logs show:
  - Remote D1 migration step completed with “No migrations to apply”.
  - Worker deploy completed and health verification succeeded.
  - That deployment checked out `deploy/hospital-api`, so it does NOT prove the new payment-gated code is live.
- Therefore, deploying the new PWA alone would be unsafe/incomplete: the live API could still allocate queue numbers before payment.
- No production API deployment, Pages deployment, D1 migration, merge, or release was performed in this session.
- The user was asked to explicitly authorize updating/deploying the production Hospital API Worker and then deploying the PWA. No approval had been received as of this handoff.
- Do not deploy the production Worker, run migrations, merge PR #3, or publish the PWA until the user explicitly approves the production deployment scope.
- Before deployment, compare the dedicated API branch and feature branch carefully; port only the required booking/payment logic and required tests/config without overwriting licensing, security, or other live API features. Confirm whether any schema changes are actually needed. Avoid migrations if the existing schema suffices.

### Remaining work checklist (continue from here)

1. Refresh current GitHub state: feature branch HEAD, PR #3, latest Actions runs/jobs/artifacts. The run IDs above are historical snapshots and may have completed since this note was written.
2. Finish and validate the doctor date-wise calendar requirement: show the total booked patient count for each date, and reveal patient details only after the doctor selects a date. Inspect both PWA and Android paths; do not claim complete until verified.
3. Validate contiguous out-of-station interval behavior, including blocking bookings during absence and reopening on return date. Preserve existing saved schedules and backward compatibility.
4. Recheck Settings shortcut absence and preserve the public booking page/link.
5. Validate patient live current-serving queue updates in both PWA and Android against server state.
6. Review payment and receptionist UI end-to-end: pending online booking, staff UPI verification, full cash collection for walk-in, stable booking reference, shared sequential queue, and no ticket before payment.
7. Run one consolidated final backend/PWA and Android test workflow on the latest feature HEAD; inspect failed job logs rather than repeating already-passed tests unnecessarily.
8. Complete permanent-key signed APK build, verify APK certificate against the known production signing identity, verify package/application ID, and provide the actual signed APK artifact only after checks pass.
9. Prepare the API deployment branch safely. Obtain explicit user approval before deploying the updated production Worker or PWA. No production migration unless proven necessary and explicitly approved.
10. After approval, deploy Worker first, verify health and payment-gated booking behavior, then deploy PWA to the existing Pages project and verify the live URL. Keep APK, PWA, Worker, and installed-device verification statuses separate.
11. Update this file and `docs/PROJECT_CONTEXT_HANDOFF.md` after each major verified milestone.

### User's latest instruction

The user asked: “add cht and progress to git memory”. This section records this session's changes, verified state, deployment blocker, and next actions. Continue direct GitHub work; user does not want local coding/build instructions. Do not repeat completed tests without a reason.

## 14. Patient payment declaration and three-minute queue claim — 11 December 2026

The user confirmed Option B for online booking:

- The clinic uses its normal bank-account UPI QR. No merchant gateway or automatic bank confirmation is required.
- The patient books and sees a three-minute payment activity window. The patient page displays: “Your queue number will be given in 3min once payment over.”
- Within that window, the patient taps **Payment completed**. This is a patient declaration only; it does not mark the payment VERIFIED or COLLECTED.
- The server then issues a positive queue number from the shared clinic/doctor/date sequence. Queue issuance and payment verification remain separate.
- Reception checks the actual clinic bank/UPI account credit when the patient arrives and records/decides payment status in the clinic app.
- The public claim endpoint validates the booking reference plus appointment QR token, limits attempts, enforces the three-minute window, is idempotent after a number is issued, and uses the existing unique queue key/retry logic.
- A late claim returns PAYMENT_WINDOW_EXPIRED and directs the patient to reception. A queue number already issued remains retrievable after the window expires.
- Added backend integration tests for successful declaration, idempotent repeat, payment remaining PENDING, invalid token, and three-minute expiry.
- PWA now shows the three-minute countdown and Payment completed action. Patient live lookup was corrected to consume the backend results/current-serving fields and explicitly show “Consultation has not started” when no consultation is active.
- Android repository/API and patient confirmation UI now include the same queue claim action and a three-minute countdown. CI must confirm compilation.
- Removed the duplicate **Book for Patient** shortcut from Reception. The **Register Walk-in** action and its walk-in registration/payment workflow remain.
- No production API/Pages deployment, PR merge, migration, or APK release has been performed. Feature branch only.
- Latest code commit in this implementation chain: 6d8a88fcd718652eaa6879ce7736da8d81fddc34. The project-memory documentation updates then advanced the branch to 20860972fac1e3ef3560c1a194f3221c29d11208. PR #3 remains open and unmerged.
- Earlier CI run 48716888794 was cancelled by a newer push. Latest CI run 48717012828 for the documentation-updated HEAD was pending at inspection. Common APK workflow run 48716974320 was still in progress (debug build plus permanent-key signed production build). Neither is a pass yet.

Important distinction: a patient tap is not proof of payment. Reception must independently verify the actual bank-account credit; do not automatically mark payment as verified from the patient declaration.
