# DOCTOR APPOINTMENT — independent hospital deployment

## Agreed deployment model

- One common Android APK is intended for all hospitals. It contains no hospital-specific Worker URL; on first launch, the hospital enters and verifies its own dedicated Worker address.
- Each hospital owns a separate Cloudflare account, Worker, and D1 database.
- A hospital's doctor and receptionist devices connect to that hospital's Worker.
- Each hospital connects its own Google Drive/OAuth account for its records.
- A hospital's database must never be shared with another hospital.
- The existing production Worker and D1 database are not changed by this template.

**Android milestone status:** the app now asks for a hospital Worker URL on first launch, verifies `/api/health`, requires `singleHospitalMode: true` plus security/bootstrap configuration, saves the selected URL, and uses it to construct the API client. Offline drafts, Drive upload queues, local staff credentials, and alert logs are stored in a server-specific private directory. The existing build-time server keeps the legacy directory so an existing clinic's local files are not silently moved. The app intentionally has no server-switch control after setup; a device is bound to one hospital. This milestone still requires automated build/test validation and end-to-end tests against two independently deployed Workers before it can be called production-ready.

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
8. Open the deployed Worker URL plus `/api/health`. Continue only when it reports `ok: true`, `singleHospitalMode: true`, `securityConfigurationReady: true`, and `bootstrapSetupReady: true`.
9. Keep the Worker URL private to the clinic's setup workflow. The URL is an address, not an authentication credential; staff still must sign in and the Worker must enforce authorization.

After step 9, the hospital Wrangler template enables `SINGLE_HOSPITAL_MODE = "true"`. This Worker can register exactly one clinic. It will refuse a second active invitation and refuse additional clinic registrations after the first clinic is created.

To issue the one-time invitation code, open the shared patient website's owner tool with this hospital's Worker URL:

`https://doctor-appointments-pwa.pages.dev/owner.html?api=https%3A%2F%2FYOUR-HOSPITAL-WORKER.workers.dev`

Enter that hospital's `BOOTSTRAP_SETUP_SECRET` in the owner tool and generate the code. The secret is sent directly to that Worker and is not stored in the page. Never put it in the APK or commit it to GitHub. Share only the returned `DAP-...` invitation code with the clinic's doctor/owner. It is shown once and expires after the selected period. The Worker permits only one active code at a time. The hospital's doctor and receptionist devices then use the same Worker URL in the APK.



## Isolation rules

- Never point two hospitals at the same D1 database.
- Never copy a production database ID or secret from another clinic's Wrangler configuration.
- Never put credentials, OAuth client secrets, or signing secrets in the APK, source control, or a public document.
- Each Android installation is bound to the Worker selected at first setup; there is no in-app server switch. Offline drafts, staff credentials, Drive upload queues, alerts, generated registers and receipts are namespaced by Worker. Do not clear app data when changing phones or reinstalling; first preserve any unsent items.
- A separate Cloudflare account distributes each hospital's Worker/D1 usage. It does not make Cloudflare resources automatically provision themselves; each account owner must create and deploy their own resources.

## Current production protection

The existing `backend/wrangler.toml` remains the configuration for the currently deployed service. Do not replace its database ID or deploy a hospital template over it. The Android app now verifies and saves a Worker URL on first launch. The shared patient PWA accepts the hospital Worker in its `api` query parameter, and newly registered clinics receive booking links and QR codes that retain their own Worker URL.


## Google Drive configuration per hospital

Google Drive OAuth is configured on the Worker, never inside the APK. Each hospital must own or authorize its own Google Cloud OAuth client. Do not reuse another hospital's OAuth client or refresh token.

For a Worker named `doctor-appointment-clinic-a-api`, its callback URL is:

`https://doctor-appointment-clinic-a-api.<account-subdomain>.workers.dev/api/oauth/google-drive/callback`

Use that exact callback URL in the Google Cloud OAuth client's **Authorized redirect URIs**. Then, from the hospital's `backend` deployment directory, set the three values on that hospital's Worker:

```bash
npx wrangler secret put GOOGLE_OAUTH_CLIENT_ID
npx wrangler secret put GOOGLE_OAUTH_CLIENT_SECRET
npx wrangler secret put GOOGLE_OAUTH_REDIRECT_URI
```

Paste the matching OAuth client ID, client secret, and exact callback URL when Wrangler prompts. Although the client ID and redirect URI are not confidential in the same way as the client secret, storing all three as Worker secrets keeps the setup consistent and avoids placing them in the APK or repository.

After deployment, open `https://<that-hospital-worker>.workers.dev/api/health`. Continue only when `driveOAuthConfigured: true`, `securityConfigurationReady: true`, and `bootstrapSetupReady: true` are shown. Then sign in to that hospital's DOCTOR APPOINTMENT app as its administrator, open the Google Drive connection option, and authorize the hospital's own Google account.

The Worker uses the OAuth credentials configured in its own Cloudflare account and stores the encrypted refresh token in that Worker’s own D1 database. A successful `/api/health` response may still show `driveOAuthConfigured: false`; automatic Drive backup is not ready until this is true and an actual connection succeeds. Never reuse another hospital's OAuth client secret or token.


## Patient booking links across hospital Workers

The shared patient PWA accepts a validated `?api=https://...` parameter. When a clinic is registered, its Worker creates a booking link containing that Worker URL and the clinic ID. The PWA and the clinic QR code preserve those values, so a patient opening Clinic A's link calls Clinic A's Worker, while Clinic B's link calls Clinic B's Worker. Do not remove the `api` parameter from clinic booking links or QR codes.


## Permanent Android signing key — final APK requirement

The automatic CI APK is a debug build and uses a temporary CI signing key. It is useful for build verification only; it is not the final distributable APK and must not be used for updates because the temporary key changes between runs.

The verified APK workflow at `.github/workflows/build-debug-apk.yml` now has an optional signed-release job. It creates both a signed APK and AAB after these three GitHub Actions repository secrets are configured:

- `ANDROID_KEYSTORE_BASE64` — the base64-encoded permanent `.jks` keystore file
- `ANDROID_KEYSTORE_PASSWORD` — keystore password
- `ANDROID_KEY_PASSWORD` — private-key password

The key alias must be `upload`. Add secrets in the repository's **Settings → Secrets and variables → Actions** page, then manually run **Actions → DOCTOR APPOINTMENT - Build Live-Connected APK → Run workflow**. The signed-release job runs only for a manual workflow run; normal pushes continue to build the debug verification APK only.

Use the original signing keystore if it exists; that is the only safe way to update an already-installed copy signed with that key. If the original key cannot be recovered, a new permanent key can be created only after the owner accepts that Android may refuse to install it over the existing app. Do not uninstall the current app or clear its data to work around a signature mismatch before preserving clinic records. Never commit the keystore or its passwords to the repository.
