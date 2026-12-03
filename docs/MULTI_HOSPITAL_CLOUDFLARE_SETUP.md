# DOCTOR APPOINTMENT — independent hospital deployment

## Agreed deployment model

- One common Android APK is intended for all hospitals.
- Each hospital owns a separate Cloudflare account, Worker, and D1 database.
- A hospital's doctor and receptionist devices connect to that hospital's Worker.
- Each hospital connects its own Google Drive/OAuth account for its records.
- A hospital's database must never be shared with another hospital.
- The existing production Worker and D1 database are not changed by this template.

**Implementation status:** this document and the Wrangler template establish the deployment pattern. The Android app still uses its current build-time API URL; the in-app first-run server-address setup and safe per-server local-data partitioning are not implemented yet. Do not distribute this build as the completed multi-hospital APK.

## Create one hospital's backend

Perform these steps while signed in to that hospital's own Cloudflare account.

1. Create a new D1 database, for example `doctor-appointment-clinic-a-db`.
2. Copy `backend/wrangler.hospital-template.toml` to `backend/wrangler.toml` in that hospital's deployment copy.
3. Replace every `HOSPITAL-SLUG` with a short unique slug and replace the D1 `database_id` with the ID from that account. Do not reuse another hospital's database ID.
4. Keep `binding = "DB"` and `migrations_dir = "migrations"`.
5. From the `backend` directory, apply the schema to this database:
   `npx wrangler d1 migrations apply doctor-appointment-<hospital-slug>-db --remote`
   Use the exact database name configured in that hospital's Wrangler file.
6. Set independent random secrets for this Worker. Never reuse secrets between hospitals:
   - `npx wrangler secret put SESSION_SIGNING_SECRET`
   - `npx wrangler secret put DRIVE_TOKEN_ENCRYPTION_KEY`
   - `npx wrangler secret put BOOTSTRAP_SETUP_SECRET` (at least 24 characters)
   - Configure that hospital's Google Drive OAuth client secrets separately when Drive connection is enabled.
7. Deploy from the `backend` directory with `npx wrangler deploy`.
8. Open the deployed Worker URL plus `/api/health`. Continue only when it reports `ok: true`, `securityConfigurationReady: true`, and `bootstrapSetupReady: true`.
9. Keep the Worker URL private to the clinic's setup workflow. The URL is an address, not an authentication credential; staff still must sign in and the Worker must enforce authorization.

## Isolation rules

- Never point two hospitals at the same D1 database.
- Never copy a production database ID or secret from another clinic's Wrangler configuration.
- Never put credentials, OAuth client secrets, or signing secrets in the APK, source control, or a public document.
- Never switch a device to another hospital server while unsent drafts or Drive uploads exist. The future app setup flow must first back up/export or explicitly resolve those items and must keep each server's local cache separate.
- A separate Cloudflare account distributes each hospital's Worker/D1 usage. It does not make Cloudflare resources automatically provision themselves; each account owner must create and deploy their own resources.

## Current production protection

The existing `backend/wrangler.toml` remains the configuration for the currently deployed service. Do not replace its database ID or deploy a hospital template over it. The current app continues to use its existing configured API URL until the dynamic server-selection milestone is completed and tested.
