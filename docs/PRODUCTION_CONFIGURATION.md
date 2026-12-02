# DOCTOR VISIT production configuration checklist

This repository contains application source code. It is not production-ready until the deployment owner completes the configuration below and verifies the live environment.

## Required Cloudflare Worker secrets

Set these with Wrangler from the `backend/` directory. Never put secret values in Android, PWA source, GitHub commits, or screenshots.

- `SESSION_SIGNING_SECRET`: a cryptographically random secret of at least 32 bytes.
- `DRIVE_TOKEN_ENCRYPTION_KEY`: a separate cryptographically random key of at least 32 bytes.
- `BOOTSTRAP_SETUP_SECRET`: a one-time administrator provisioning secret of at least 24 characters. Keep it private and remove/rotate it after the first administrator account has been claimed.

Example commands (run locally in a trusted terminal; generate your own secret values):
```sh
npx wrangler secret put SESSION_SIGNING_SECRET
npx wrangler secret put DRIVE_TOKEN_ENCRYPTION_KEY
npx wrangler secret put BOOTSTRAP_SETUP_SECRET
```

The Worker intentionally refuses authenticated application operations when the session-signing or Drive-encryption secrets are missing. The administrator bootstrap endpoint returns HTTP 503 until a strong bootstrap secret is configured, and HTTP 403 when the supplied one-time secret is incorrect.

## First verified clinic record

Production migrations create the schema and static staff-role values only; they do not insert demonstration hospitals, doctors, phone numbers or UPI IDs. Before claiming the first administrator, provision the real hospital, branch, doctor, chamber location, weekly schedule and hospital settings using verified information. A clearly marked SQL template is available at `backend/templates/first_clinic_setup.sql.example`; replace every placeholder and review the values before running it against the intended D1 database. Demonstration clinic records are isolated under `backend/tests/fixtures/` and must never be used for real patients.

## First administrator provisioning

The bootstrap secret is a server-side setup credential. It must not be compiled into the Android app or exposed in the public PWA. A trusted deployment operator should provision the first administrator through the protected API using the `X-Bootstrap-Secret` request header, then remove or rotate `BOOTSTRAP_SETUP_SECRET`. The administrator can subsequently sign in through DOCTOR VISIT using their own username and password.

Do not publish the bootstrap secret or include it in support messages. Do not use the seeded demonstration clinic for real patients until its identity, contact details, schedules, and payment information have been replaced with verified clinic data.

## Database and deployment

Before enabling public bookings:

1. Create the production D1 database and replace the placeholder `database_id` in `wrangler.toml`.
2. Set real `APP_BASE_URL` and `ALLOWED_ORIGINS` values.
3. Configure Google OAuth credentials only if the clinic wants Drive backup.
4. Apply migrations to the intended production database.
5. Deploy the Worker and PWA, then verify `/api/health`, booking, staff login, register close, and Drive retry (if enabled).
6. Confirm the production clinic records and UPI details with the clinic owner.
7. Review Cloudflare access controls, backups, retention, and privacy notices before inviting patients.
8. Before opening bookings for each clinic date, have the doctor or authorised staff explicitly publish the doctor's location and chamber status. If no availability record exists, the status remains NOT CONFIRMED and patient bookings are blocked; the system never assumes the doctor is in chamber.

## Android API connection

For an Android build, set `DOCTOR_VISIT_API_BASE_URL` in the build environment or add the same variable to the root `.env` file (the file is ignored by Git). Use the deployed Worker origin only, without `/api` or a trailing slash. The Android build reads this value into `BuildConfig`; never put signing, encryption, bootstrap, or Google OAuth secrets in this variable or in the app.

## Patient PWA API connection

The PWA is static HTML and does not automatically receive Cloudflare Pages environment variables inside browser JavaScript. Before publishing the PWA, edit `pwa/config.js` and set `window.DOCTOR_VISIT_API_BASE` to the deployed Worker origin only (for example, `https://your-worker.your-subdomain.workers.dev`, with no `/api` suffix). Alternatively, configure a same-origin `/api/*` proxy and leave the value empty. The Worker `ALLOWED_ORIGINS` must include the exact deployed Pages origin. Never put Worker secrets in `config.js`.

The PWA queue lookup searches the selected clinic and current India-local operating date using either the booking reference or registered mobile number. It requires an online connection. An offline booking draft is stored only on that device; it is not a confirmed appointment and is not automatically submitted. The patient must reconnect and submit again.

The GitHub Actions debug build creates a temporary Android debug keystore on the runner when none exists. This is only for CI validation; it is not the Play Store upload key and must not be used as the permanent production signing identity.

## Validation

The GitHub Actions workflow runs backend tests and Android unit/build tasks on pull requests to `main`. A green pull request check is necessary but does not replace a live production smoke test. No production deployment should be described as complete until real Cloudflare resources and secrets have been configured and tested.
