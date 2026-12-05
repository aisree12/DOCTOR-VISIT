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
