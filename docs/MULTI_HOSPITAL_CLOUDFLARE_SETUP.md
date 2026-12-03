# DOCTOR APPOINTMENT — independent hospital deployment

## Agreed deployment model

- One common Android APK is intended for all hospitals.
- Each hospital owns a separate Cloudflare account, Worker, and D1 database.
- A hospital's doctor and receptionist devices connect to that hospital's Worker.
- Each hospital connects its own Google Drive/OAuth account for its records.
- A hospital's database must never be shared with another hospital.
- The existing production Worker and D1 database are not changed by this template.

**Android milestone status:** the app now asks for a hospital Worker URL on first launch, verifies `/api/health` and required security/bootstrap configuration, saves the selected URL, and uses it to construct the API client. Offline drafts, Drive upload queues, local staff credentials, and alert logs are stored in a server-specific private directory. The existing build-time server keeps the legacy directory so an existing clinic's local files are not silently moved. The app intentionally has no server-switch control after setup; a device is bound to one hospital. This milestone still requires automated build/test validation and end-to-end tests against two independently deployed Workers before it can be called production-ready.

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

After step 9, The hospital Wrangler template enables `SINGLE_HOSPITAL_MODE = "true"`. This Worker can register exactly one clinic. It will refuse a second active invitation and refuse additional clinic registrations after the first clinic is created.

Then, Generate the clinic's one-time invitation code using the Worker URL and the `BOOTSTRAP_SETUP_SECRET` that was set for this hospital. Run this from a trusted owner computer; the secret must not be embedded in the APK or committed to GitHub:

```bash
curl --fail --silent --show-error -X POST "https://YOUR-HOSPITAL-WORKER.workers.dev/api/owner/registration-codes" \
  -H "X-Bootstrap-Secret: YOUR_HOSPITAL_BOOTSTRAP_SETUP_SECRET" \
  -H "Content-Type: application/json" \
  -d '{"expiresInDays":7}'
```

Share only the returned `DAP-...` invitation code with the clinic's doctor/owner. It is shown once and expires after the selected period. The Worker permits only one active code at a time. The hospital's doctor and receptionist devices then use the same Worker URL in the APK.



## Isolation rules

- Never point two hospitals at the same D1 database.
- Never copy a production database ID or secret from another clinic's Wrangler configuration.
- Never put credentials, OAuth client secrets, or signing secrets in the APK, source control, or a public document.
- Never switch a device to another hospital server while unsent drafts or Drive uploads exist. The future app setup flow must first back up/export or explicitly resolve those items and must keep each server's local cache separate.
- A separate Cloudflare account distributes each hospital's Worker/D1 usage. It does not make Cloudflare resources automatically provision themselves; each account owner must create and deploy their own resources.

## Current production protection

The existing `backend/wrangler.toml` remains the configuration for the currently deployed service. Do not replace its database ID or deploy a hospital template over it. The current app continues to use its existing configured API URL until the dynamic server-selection milestone is completed and tested.


## Google Drive configuration per hospital

Google Drive OAuth is configured on the Worker, never inside the APK. Each hospital must own or authorize its own Google Cloud OAuth client and set these Worker secrets/variables for its deployment:

- `GOOGLE_OAUTH_CLIENT_ID`
- `GOOGLE_OAUTH_CLIENT_SECRET` (secret)
- `GOOGLE_OAUTH_REDIRECT_URI` (must point to that hospital Worker's `/api/oauth/google-drive/callback` endpoint)

The Worker uses the OAuth credentials configured in its own Cloudflare account and stores each clinic's encrypted refresh token in that Worker’s own D1 database. A successful `/api/health` response may still show `driveOAuthConfigured: false`; complete the Drive OAuth setup before promising automatic Drive backup for that hospital. Do not reuse another hospital's OAuth client secret or token.


## Patient booking links across hospital Workers

The shared patient PWA accepts a validated `?api=https://...` parameter. When a clinic is registered, its Worker creates a booking link containing that Worker URL and the clinic ID. The PWA and the clinic QR code preserve those values, so a patient opening Clinic A's link calls Clinic A's Worker, while Clinic B's link calls Clinic B's Worker. Do not remove the `api` parameter from clinic booking links or QR codes.
