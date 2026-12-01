# DOCTOR VISIT — Stage 2 Production Setup, Deployment & Recovery Guide

**Developed by SVANAM SOFTS** — Vijayapura, Karnataka, India

---

## 1. Integrations Awaiting Owner Credentials

Do not commit any secrets to Git. Configure the following owner-provided values before going live:

| Integration | Parameter / Secret | Where Configured | Status |
|---|---|---|---|
| Cloudflare Account & D1 | `database_id` in `backend/wrangler.toml`, `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID` | Cloudflare Dashboard & GitHub Secrets | Awaiting owner configuration |
| Worker Auth & Encryption | `SESSION_SIGNING_SECRET`, `DRIVE_TOKEN_ENCRYPTION_KEY`, optional `BOOTSTRAP_SETUP_SECRET` | `wrangler secret put <NAME>` | Awaiting owner configuration |
| Google Drive OAuth (Per Hospital) | `GOOGLE_OAUTH_CLIENT_ID`, `GOOGLE_OAUTH_CLIENT_SECRET`, `GOOGLE_OAUTH_REDIRECT_URI` | Google Cloud Console + `wrangler secret put` | Awaiting owner configuration |
| Android Production API Endpoint | `DOCTOR_VISIT_API_BASE_URL` (HTTPS Worker URL) | `.env` / Secrets panel (`BuildConfig.DOCTOR_VISIT_API_BASE_URL`) | Awaiting deployed Worker URL |
| Android Release Signing | `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` | CI / Build environment variables | Awaiting release keystore |

---

## 2. Cloudflare D1 & Worker Setup

1. Create the shared multi-hospital D1 database:
   ```bash
   cd backend
   npx wrangler d1 create doctor-visit-db
   ```
2. Copy the returned `database_id` into `backend/wrangler.toml` (`<YOUR_CLOUDFLARE_D1_DATABASE_ID>`).
3. Apply relational schema and initial pilot clinic seed:
   ```bash
   npx wrangler d1 migrations apply doctor-visit-db --remote
   ```
4. Set required Cloudflare Worker secrets (never stored in frontend code):
   ```bash
   openssl rand -base64 32 | npx wrangler secret put SESSION_SIGNING_SECRET
   openssl rand -base64 32 | npx wrangler secret put DRIVE_TOKEN_ENCRYPTION_KEY
   npx wrangler secret put GOOGLE_OAUTH_CLIENT_ID
   npx wrangler secret put GOOGLE_OAUTH_CLIENT_SECRET
   npx wrangler secret put GOOGLE_OAUTH_REDIRECT_URI
   ```
5. Deploy Worker:
   ```bash
   npx wrangler deploy
   ```

---

## 3. Google Cloud OAuth Setup (Per-Hospital Google Drive)

1. In Google Cloud Console, create an OAuth 2.0 Web Application client.
2. Add the authorized redirect URI: `https://<YOUR_WORKER_DOMAIN>/api/oauth/google-drive/callback`.
3. Configure OAuth consent screen requesting only `https://www.googleapis.com/auth/drive.file` and `https://www.googleapis.com/auth/userinfo.email`.
4. Each hospital administrator connects their **own** Google Drive from **Admin -> Connect Google Drive**.
5. Refresh tokens are AES-GCM encrypted in `hospital_drive_connections` on the server and never sent to the browser or Android client.
6. Files are uploaded into: `DOCTOR VISIT / <Hospital Name> / <Year> / <Month> / Daily Register PDFs/YYYY-MM-DD_Daily_Register_<HospitalName>.pdf`.

---

## 4. Cloudflare Pages (PWA) & Android Packaging

- **PWA**: Deploy `/pwa` to Cloudflare Pages (`npx wrangler pages deploy pwa --project-name=doctor-visit-pwa`), and route `/api/*` to the Cloudflare Worker (or set `window.DOCTOR_VISIT_API_BASE`).
- **Android**: Set `DOCTOR_VISIT_API_BASE_URL=https://<YOUR_WORKER_DOMAIN>` in `.env` (or AI Studio Secrets), then run:
  ```bash
  gradle :app:assembleRelease   # or :app:bundleRelease for Google Play
  ```

---

## 5. First-Run Hospital Administrator Setup (No Hardcoded Passwords)

No default or backdoor passwords exist in the database. On first launch of Doctor / Reception / Admin on a newly provisioned hospital:
1. Open any staff tab -> the app checks `/api/auth/bootstrap-status` and presents the **Claim Hospital Administrator Account** form.
2. Enter a username and strong password (min 8 characters).
3. The server hashes it with PBKDF2-SHA256 (`100,000` iterations + random salt) and locks further bootstrap claims for that hospital.
4. The administrator can then create Doctor and Receptionist accounts and reset staff passwords from Admin settings.

---

## 6. Backup, Retention & Recovery

- **Daily Closing**: Generates A4 landscape PDF locally, uploads to the hospital's connected Drive (or queues as `PENDING_RETRY` if offline), records immutable `daily_registers` & `daily_closures`, and resets only active `queue_entries` upon explicit confirmation.
- **D1 Backups**: Export snapshots regularly with `npx wrangler d1 export doctor-visit-db --remote --output=backup.sql`.
- **Retention**: Configurable per hospital in `hospital_settings.retention_policy_days` (default `365` days); no automatic deletion of patient/payment records occurs without hospital policy approval.
