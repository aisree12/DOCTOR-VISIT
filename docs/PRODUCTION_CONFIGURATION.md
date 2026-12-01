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

## Validation

The GitHub Actions workflow runs backend tests and Android unit/build tasks on pull requests to `main`. A green pull request check is necessary but does not replace a live production smoke test. No production deployment should be described as complete until real Cloudflare resources and secrets have been configured and tested.
