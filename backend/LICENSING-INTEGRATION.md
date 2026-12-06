# DOCTOR APPOINTMENT — Central Licence Integration

## Current deployment state (6 December 2026)

The licensed edition is verified on isolated staging infrastructure. It has **not** been deployed to production.

- Hospital API staging Worker: `https://doctor-appointments-api-licensed-staging.ezygames1234.workers.dev`
- Central licensing staging Worker: `https://svanamsofts-clinic-licensing-staging.ezygames1234.workers.dev`
- Hospital staging D1: `doctor-appointment-licensed-staging`
- Central licensing staging D1: `svanamsofts-clinic-licenses-staging`
- Central owner console: `https://svanamsofts-clinic-licensing-staging.ezygames1234.workers.dev/owner`

Successful staging deployment and verification runs:
- Hospital API staging deployment: https://github.com/aisree12/DOCTOR-VISIT/actions/runs/47628841251
- Central licensing staging deployment: https://github.com/aisree12/DOCTOR-VISIT/actions/runs/47629073427
- Latest integration verification: https://github.com/aisree12/DOCTOR-VISIT/actions/runs/47631630253

The separate integration branch is the reviewed source for the licensed APK workflow. The old `feature/licensed-edition` branch has eight commits not in its ancestry, but their clinic customer metadata, owner dashboard search/details, migration, and related test changes are already present on this integration branch. Do not merge the old branch blindly.

## Hospital Worker configuration

The dedicated licensed-edition staging Worker uses:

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

The isolated staging deployment has passed backend, PWA, central licensing, Android unit, and Android compilation checks. It does not replace end-to-end real-device validation of notifications, clinic switching, sign-out, and live PWA/Android state consistency.

## Production release boundary

- No production Worker, production D1, production Pages site, existing clinic record, or original APK has been changed by this integration.
- The licensed APK workflow refuses to build unless `DOCTOR_VISIT_API_BASE_URL` points to a verified HTTPS production hospital API (not staging), whose `/api/health` reports security configuration and central licensing configuration ready.
- The workflow also requires the permanent Android signing keystore secrets and verifies the APK certificate SHA-256 against the approved permanent certificate.
- The production API URL and its live licensed configuration are not yet verified. Therefore a production APK is not yet safe to issue.
- Production backend deployment requires separate explicit approval. A request to build the APK does not authorize production backend deployment.
