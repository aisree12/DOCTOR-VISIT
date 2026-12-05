# DOCTOR APPOINTMENT — Central Licence Integration

This integration is isolated on `integration/licensed-edition-review`. It is not deployed to a live Worker and must not be merged into `main` or the production deployment branch until staging verification is complete.

## Hospital Worker configuration

Configure these two values only on the dedicated licensed-edition staging Worker:

- `LICENSING_SERVICE_URL`: HTTPS base URL of the dedicated central licensing staging Worker (no trailing slash).
- `LICENSE_ISSUER_SECRET`: issuer secret matching the central licensing staging Worker. Store it as a Worker secret; never put it in Android, PWA JavaScript, Git, or chat.

The central service uses its own dedicated D1 database. Do not point the licensed edition at the existing live clinic database or production licensing service during initial tests.

## Behaviour

- After a clinic registration commits successfully to its own hospital database, the hospital Worker registers that clinic with the central service. The central service creates the 90-day trial and supplies UTC timestamps.
- If the central service is temporarily unavailable during registration, the clinic account remains created with `licensePending: true`. New bookings and staff write operations fail closed until verification recovers.
- Patient PWA booking requests are checked server-side at `POST /api/public/bookings`. Expired, suspended, or unverifiable licences cannot create bookings.
- Authenticated Android/staff clients can read `GET /api/license/status`. The response contains the central service's `license` object, including status, trial start, expiry, server time, and days remaining.
- Staff read-only screens remain accessible after expiry. All authenticated staff methods other than GET, HEAD, and OPTIONS are licence-gated.
- The central service is the sole authority for trial expiry. The hospital Worker does not compare expiry against a phone clock.

## Verification

Run `node --test backend/tests/*.test.mjs`, `node --test pwa/tests/*.test.mjs`, and `npm test` from `backend/licensing`. The isolated GitHub Actions workflow runs these suites and Android unit tests.

Before any real clinic is connected, deploy only to the separate staging Worker and D1 database, test dummy clinics for active, expired, suspended, and unavailable-service states, and confirm that the patient PWA and Android app show the same central licence state.

## Safety boundary

No production Worker, production D1, Cloudflare Pages site, existing clinic record, or original APK is changed by this branch. Production rollout requires separate approval after staging tests pass.
