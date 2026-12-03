# DOCTOR APPOINTMENT — Chat Work Memory
**Snapshot date:** 3 December 2026  
**Repository:** `aisree12/DOCTOR-VISIT`  
**Branch:** `main`  
**Official app name:** DOCTOR APPOINTMENT (singular)  
**Android package:** `com.aistudio.doctorvisit.vjpkqr`  
**PWA:** https://doctor-appointments-pwa.pages.dev

## 1. Product direction and owner requirements
- Deliver one common Android APK that can be configured independently by each hospital.
- Each hospital operates its own Cloudflare account, Worker API, D1 database, Google OAuth client and Google Drive.
- All staff devices belonging to one hospital connect to that hospital's Worker and database and synchronize.
- Hospital data must remain isolated. Hospital A must never see Hospital B's patients, appointments, payments or documents.
- The same APK is intended for every hospital. First launch asks for that hospital's HTTPS Worker API address, validates it, and saves it on the device.
- Clinic registration uses an invitation code issued for that hospital's own backend.
- The owner will configure each hospital backend separately with guided assistance after the APK is ready.
- Keep the solution on free tiers where practical. Do not activate paid services without explicit approval.
- The user is a beginner and does not want to write code or perform unnecessary technical work.
- Never describe a debug APK as the final production APK.

## 2. Latest implementation and verification
Latest reported source commit before this handover:
`6433b7cb35ea98ca9ead451cb1873a007da59637`

Implemented in that work:
- Removed the central hospital Worker URL from the common APK build workflow.
- First-launch server setup starts with a blank Worker address field.
- Setup checks the Worker health response, including `singleHospitalMode: true`, as well as security/bootstrap readiness; shared Workers are rejected.
- Added backend tests for the dedicated-hospital health flag.
- Added backend test coverage for separate Workers using different Google OAuth client IDs, callback URIs, Drive token stores, and OAuth state isolation.
- Updated the multi-hospital setup guide with per-hospital Google OAuth configuration and callback URI instructions.
- Updated build workflow/artifact naming to DOCTOR APPOINTMENT.
- Latest reported CI run `47051056250`: Android unit tests and backend/PWA tests passed; Cloudflare deployment concluded successfully.
- APK workflow run `47051056208`: debug APK job succeeded; permanent-key release job was skipped because GitHub Actions signing secrets were not configured.

## 3. APK currently available — NOT final production release
A common debug-signed APK was extracted and verified:
- File: `DOCTOR-APPOINTMENT-common-debug.apk`
- Size: approximately 23.2 MB
- SHA-256: `2acce4d70c3c94685d8c2799edfe0028577335cb1fd008f78f6c5a6030120639`
- Workflow artifact: `15691444215`
- Artifact name: `doctor-appointment-common-apk`
- Artifact expiry reported: 10 December 2026.

This is a temporary CI debug-signed build, **not the final permanent-key release**. Do not install it as the production app or rely on it for future signed upgrades.

## 4. Permanent signing — remaining external action
A permanent upload keystore and a private backup archive were prepared:
- Backup archive: `DOCTOR-APPOINTMENT-SIGNING-KEY-BACKUP.zip`
- Contains the keystore, certificate details, and a private instructions/secrets file.
- Do not paste or expose keystore passwords or base64 key material in chat or commit them to Git.

The repository needs these GitHub Actions repository secrets:
- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_PASSWORD`

The user must add these once in GitHub:
**Repository → Settings → Secrets and variables → Actions → New repository secret.**

The connected GitHub actions available in this workflow cannot create repository Actions secrets or dispatch the manual workflow. Do not claim the secrets are configured. After they are added, trigger the permanent-key release workflow and verify the APK signer certificate SHA-256 before calling it final. The signing alias in the current Gradle configuration is `upload`.

## 5. Important application behavior already requested/implemented
- App branding everywhere: **DOCTOR APPOINTMENT**, singular.
- Doctor status indicators: In Chamber (dark green), Delayed (dark orange), Out of Station (dark red), with flashing emphasis.
- Use current India-local operating date; do not hard-code a demo date.
- Doctor dashboard date range uses calendar date pickers and a Use Today action.
- Patient UPI QR opens an available UPI payment app chooser; do not show a confusing “Payment Pending” status. Receptionist verifies payment when the patient arrives; cash is supported.
- A patient who missed their queue and returns should receive priority accommodation.
- Doctor and receptionist updates should synchronize.
- Daily register PDF should omit arrival time, consultation start and status; include place and full mobile number.
- Clinic staff should not need Google sign-in. The clinic owner's Google Drive OAuth is for that hospital's backup integration.
- Developer credit: SVANAM SOFTS.

## 6. Multi-hospital deployment model
Each hospital needs its own:
1. Cloudflare account and dedicated Worker.
2. D1 database, with the required migrations applied.
3. Worker secrets/environment values, including its own Google OAuth client ID/secret, redirect URI, session signing secret, and Drive token encryption key.
4. Google OAuth consent/client configuration and its own Google Drive connection.
5. Bootstrap/invitation setup for that hospital.

The Android APK cannot create Cloudflare resources inside a hospital owner's account automatically. The hospital owner must authorize/configure their own resources. The existing deployment guide is:
`docs/MULTI_HOSPITAL_CLOUDFLARE_SETUP.md`

The common APK must never be compiled with one hospital's private Worker URL or credentials.

## 7. Remaining engineering checks before declaring production complete
1. Audit every Android local persistence location (SharedPreferences, DataStore, files, caches, pending uploads, credentials, queue logs, PDFs and receipts) to confirm data is partitioned by the selected Worker/hospital. Preserve existing user data.
2. Audit every API client and direct network call to ensure all requests use the selected Worker URL; no hidden central endpoint fallback.
3. Recheck PDF/receipt storage paths and FileProvider paths for hospital-specific partitioning.
4. Review PWA browser storage and booking/QR links to confirm they remain scoped to the selected Worker.
5. Review and test the per-hospital deployment guide, including migrations, Worker variables, secrets, OAuth callback, allowed origins and app base URL.
6. Run Android, backend and PWA tests after any audit fixes.
7. Build the permanent-key signed APK and AAB; verify the signer SHA-256 and retain a secure backup.
8. Perform a two-hospital isolation test using separate real/test Workers and separate Drive accounts before claiming full end-to-end multi-hospital verification.

## 8. Safety and continuity rules
- Do not delete or clear existing clinic data to solve setup issues.
- Do not ask the user to uninstall an existing app unless data is safely backed up and the signing/upgrade implications are explained.
- Do not expose signing-key secrets.
- Do not claim a final production APK exists until the permanent signing job succeeds and its certificate is verified.
- Be transparent about anything that remains unverified, especially real-world two-hospital Google Drive isolation.
- Continue implementation directly in `aisree12/DOCTOR-VISIT`, branch `main`, wherever supported; avoid asking the user to write code.

---
This file is a project handover snapshot of the decisions, implementation state, build evidence and remaining work known on 3 December 2026. Update it when subsequent work is completed.
