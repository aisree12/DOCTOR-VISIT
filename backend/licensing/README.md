# Svanam SOFTS central clinic licensing service

This is an isolated Cloudflare Worker + D1 service for the separate licensed DOCTOR APPOINTMENT edition. It is intentionally not connected to the existing hospital Worker yet.

## Endpoints

- `GET /health` — service health.
- `POST /v1/internal/clinics/register` — clinic-Worker-only, idempotently creates a 90-day trial. Requires `X-License-Issuer-Key`.
- `GET /v1/clinics/{clinicId}/status` — public minimal status response; clinic IDs must be unguessable identifiers.
- `GET /v1/owner/clinics/status?clinicId=...` — owner status lookup; requires `Authorization: Bearer ...`.
- `POST /v1/owner/clinics/extend` — owner-only extension by 7, 15, 30, or 60 days; requires a reason.
- `POST /v1/owner/clinics/activate` — owner-only paid activation; requires a reason.

All dates are server-generated UTC timestamps. Repeated registration never resets a trial. Extensions add days after the later of current expiry or current server time. Audit records are retained.

## Deployment is intentionally not enabled yet

Before deployment, create a dedicated Cloudflare D1 database and set its database ID in a new `wrangler.toml`. Configure secrets `LICENSE_ISSUER_SECRET` and `OWNER_API_TOKEN` with long random values. Restrict the issuer secret to the clinic Worker server environment only. Never put either secret in Android, PWA JavaScript, GitHub source, or chat.

The hospital Worker must be integrated to:
1. Call internal registration only after a new clinic is committed successfully.
2. Check licence state server-side for all clinic staff and public booking/queue mutation routes.
3. Allow safe historical read/export after expiry while denying new clinic operations.
4. Keep legacy installations and existing clinic databases outside enforcement.

The current existing hospital Worker and patient PWA have not been modified or deployed by this change. Do not treat this service as active enforcement until that integration and staging tests are complete.
