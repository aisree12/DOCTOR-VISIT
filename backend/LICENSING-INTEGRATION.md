# DOCTOR APPOINTMENT licensed edition integration

This branch is an isolated development copy based on `deploy/hospital-api`.
It is **not deployed** and does not change the existing live Worker or D1 database.

## Runtime configuration

The licensed hospital Worker requires:

- `LICENSING_SERVICE_URL`: HTTPS origin of the separately deployed SvanamSOFTS licensing Worker.
- `LICENSE_ISSUER_SECRET`: Cloudflare Worker secret shared only by the licensing Worker and the licensed hospital Worker.

The licensing Worker requires:

- `LICENSE_ISSUER_SECRET`: same strong random secret as above.
- `OWNER_API_TOKEN`: a separate strong random secret used only by owner operations.
- `LICENSES`: a dedicated D1 binding for the licensing database.
- `ALLOWED_ORIGIN`: exact trusted browser origin if browser access is later needed; never use a wildcard.

Do not put any of these secrets in Git, Android, the patient PWA, or a public environment variable.
Use separate random values of at least 32 characters for the issuer and owner secrets.

## Current enforcement behaviour

- A clinic receives a server-created 90-day trial after local clinic registration succeeds.
- Trial creation is idempotent. A temporary central-service outage is repaired on the next authorised licence check.
- New patient bookings and authenticated staff write operations require an active server-side licence.
- Expired/suspended clinics receive a clear licence error. Existing records remain available through read-only staff routes.
- `GET /api/license/status` returns the current licence to an authenticated staff session.
- The device clock is not used to decide whether the clinic is licensed.
- If the central licensing service cannot be reached, booking and staff writes fail closed with `LICENSING_SERVICE_UNAVAILABLE`; read-only access remains available.

## Before any deployment

1. Create a new, dedicated licensing D1 database. Never reuse the hospital D1.
2. Deploy the central licensing Worker and apply only its own migration.
3. Configure the two secrets using Cloudflare Worker secrets, not repository files.
4. Deploy this hospital Worker to a separate staging Worker and separate staging D1.
5. Test a dummy clinic: registration, 90-day trial, expiry, 7/15/30/60-day extension, paid activation, service outage, and read-only data access.
6. Verify the patient PWA and Android licensed APK against staging.
7. Review rate limits, monitoring, backups, owner authentication and rollback.
8. Only then consider a production deployment with explicit owner approval.

Do not merge this branch into `deploy/hospital-api`, deploy it, or apply migrations to a live database as part of routine development.
