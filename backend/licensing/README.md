# Svanam SOFTS central clinic licensing service

This is an isolated Cloudflare Worker + D1 service for the separate licensed DOCTOR APPOINTMENT edition. It is intentionally not connected to the existing hospital Worker yet.

## Endpoints

- `GET /health` — service health.
- `POST /v1/internal/clinics/register` — clinic-Worker-only, idempotently creates a 90-day trial. Requires `X-License-Issuer-Key`.
- `GET /v1/clinics/{clinicId}/status` — public minimal status response; clinic IDs must be unguessable identifiers.
- `GET /owner` — secure Svanam SOFTS owner dashboard. Sign-in uses the owner key to issue an 8-hour `HttpOnly`, `Secure`, `SameSite=Strict` session cookie; the key is not stored in dashboard JavaScript or browser storage.\n- `GET /v1/owner/session`, `POST /v1/owner/session`, `POST /v1/owner/logout` — session status, sign-in, and sign-out.\n- `GET /v1/owner/clinics?q=...&limit=...` — authenticated clinic directory (up to 50 records).\n- `GET /v1/owner/clinics/audit?clinicId=...` — authenticated clinic action history.\n- `GET /v1/owner/clinics/status?clinicId=...` — owner status lookup.
- `POST /v1/owner/clinics/extend` — owner-only extension by 7, 15, 30, or 60 days; requires a reason.
- `POST /v1/owner/clinics/activate` — owner-only paid activation; requires a reason.

All dates are server-generated UTC timestamps. Repeated registration never resets a trial. Extensions add days after the later of current expiry or current server time. Audit records are retained. Dashboard sessions expire after eight hours and use HttpOnly/Secure/SameSite=Strict cookies. Sign-in attempts are rate-limited to 10 per client IP per 15-minute window; only a SHA-256 hash of the IP is stored, and old rate-limit rows are pruned after 24 hours. Apply all licensing migrations, including `0002_owner_login_attempts.sql`, before enabling the service. The owner key must only be entered on the HTTPS dashboard sign-in page. Do not use the raw bearer API from a browser or save the key in a password manager shared with clinics.

## Deployment is intentionally not enabled yet

Before deployment, create a dedicated Cloudflare D1 database and set its database ID in a new `wrangler.toml`. Configure secrets `LICENSE_ISSUER_SECRET` and `OWNER_API_TOKEN` with long random values. Restrict the issuer secret to the clinic Worker server environment only. Never put either secret in Android, PWA JavaScript, GitHub source, or chat.

The hospital Worker must be integrated to:
1. Call internal registration only after a new clinic is committed successfully.
2. Check licence state server-side for all clinic staff and public booking/queue mutation routes.
3. Allow safe historical read/export after expiry while denying new clinic operations.
4. Keep legacy installations and existing clinic databases outside enforcement.

The current existing hospital Worker and patient PWA have not been modified or deployed by this change. Do not treat this service as active enforcement until that integration and staging tests are complete.
