# DOCTOR APPOINTMENT — Chat Work Memory

**Updated:** 5 December 2026  
**Repository:** `aisree12/DOCTOR-VISIT`  
**Branch:** `main` (verify before future writes)  
**Official app name:** DOCTOR APPOINTMENT (singular)  
**Developer:** SVANAM SOFTS  
**Android package:** `com.aistudio.doctorvisit.vjpkqr`  
**Primary PWA domain previously used:** `https://doctor-appointments-pwa.pages.dev`  
**Hospital API previously used:** `https://doctor-appointment-hospital-api.ezygames1234.workers.dev`

> This is a continuity and handover record assembled from the accessible project memory and recent chat context. It is not a verbatim export of every conversation message. Treat dated build/deployment statuses as historical snapshots and re-check live GitHub Actions and Cloudflare before relying on them.

## 1. Product direction and owner requirements

- The official product name is **DOCTOR APPOINTMENT** (singular). Use this exact name in Android, PWA, patient pages, clinic/admin screens, branding, documentation and future references.
- Developer credit: **SVANAM SOFTS**.
- The user is a beginner and prefers the assistant to inspect and update GitHub directly rather than asking them to write code or perform unnecessary technical steps.
- Prefer free-tier infrastructure. Do not activate paid services without explicit approval.
- Build one common Android APK that can be configured independently by each hospital.
- Each hospital has its own Cloudflare account, dedicated Worker API, D1 database, Google OAuth client and Google Drive connection.
- Staff devices belonging to one hospital connect to that hospital's Worker/database and synchronize. Hospital data must remain isolated.
- First launch asks for the hospital's HTTPS Worker API address, validates it and saves it on the device. Do not bake one clinic's private Worker URL or credentials into the common APK.
- Clinic registration requires a one-time invitation code issued by the app owner/backend bootstrap process.
- Clinic staff do not need Google sign-in. Google OAuth is for the hospital owner's Google Drive backup integration.
- Never describe a debug APK as the final production APK.
- Preserve existing clinic/patient data. Do not clear app storage, delete records, or ask for uninstall without explaining backup and signing/upgrade implications.

## 2. First-time clinic setup — invitation code (important)

The first-time clinic onboarding flow uses a **one-time Clinic Invitation Code**. This is separate from staff password recovery.

Historical setup process recalled from the 3 December 2026 work:
1. The app owner opens the private **Owner Setup** page for the backend.
2. The owner enters the secret configured as `BOOTSTRAP_SETUP_SECRET`.
3. The owner selects **Generate Invitation Code**.
4. The page generates and displays a one-time invitation code.
5. The owner copies and shares that invitation code privately with the clinic administrator.
6. During first-time clinic registration/claim, the administrator enters the invitation code to claim and initialize the clinic.

Important distinctions:
- `BOOTSTRAP_SETUP_SECRET` is the private owner/bootstrap secret. It is **not** the invitation code.
- The actual historical invitation code and exact Owner Setup page URL were not available in the accessible chat context when this memory was updated. Do not invent either. Inspect the current repository/backend deployment and its documentation to recover the exact route/process.
- The invitation-code workflow must remain available for clinic onboarding even if staff password-reset features are removed or changed.
- Do not commit bootstrap secrets, invitation codes, passwords, signing keys, OAuth secrets, refresh tokens or other credentials into Git or this memory file.

## 3. Staff password reset — different workflow

- A separate staff password-reset feature used a temporary reset code, historically described as administrator-issued and valid for 15 minutes for a selected staff username.
- The reset code was used only after the staff member selected **Forgot / Reset Password**.
- In the 5 December work, the user requested removal of the staff reset-code UI/API workflow. The assistant's previous task context says removal was attempted on `main` and `deploy/hospital-api`; verify current source and deployed behavior before claiming complete.
- Removing the staff reset workflow must **not** remove the one-time Clinic Invitation Code / first-time clinic claim workflow described in Section 2.

## 4. Important application behavior and user requirements

- Doctor status indicators: **In Chamber** (dark green), **Delayed** (dark orange), **Out of Station** (dark red), with clear/high-visibility emphasis.
- Use the current India-local operating date; never hard-code a demo date.
- Doctor dashboard date ranges use calendar date pickers and a **Use Today** action.
- Doctor's future availability/date/location/schedule updates must persist after closing and reopening the app. On 5 December, the user explicitly confirmed that the future-date saving issue was done; do not reopen it as unfinished unless new evidence appears.
- Patient booking must be blocked when the hospital is Closed or the doctor is Out of Town/on leave/holiday, and must reopen automatically when a valid future availability date takes effect. Keep doctor and hospital status visible on the patient booking page.
- Patient booking should not be made dependent on chamber/consultation confirmation where that was removed by the agreed product flow.
- A five-day booking window was requested across PWA, Android and backend in the 5 December work; verify the current source and deployed behavior.
- Doctor and receptionist updates should synchronize.
- UPI QR should open an available UPI payment app chooser. Avoid confusing “Payment Pending” status; receptionist verifies payment when the patient arrives. Cash is supported.
- A patient who missed their queue and returns should receive priority accommodation without interrupting an active consultation; preserve the original token and record an audit event.
- Daily register PDF should omit arrival time, consultation start and status; include place and full mobile number.
- The user requested future doctor appointment dates, location and schedule updates to persist in the app after closing/reopening.
- Clinic staff should not need Google sign-in.
- User recently asked for Android settings updates and cosmetic refinements; check the latest chat/task notes and Git diff before changing these again.

## 5. Queue, register and payment behavior

- Queue ordering and patient return/hold behavior must be consistent between doctor and receptionist screens.
- If a patient is marked absent and later returns, receptionist should be able to mark the patient returned; doctor view should update, and vice versa.
- Returned/priority patients should be placed ahead of ordinary waiting patients without interrupting the active consultation.
- Original token remains unchanged.
- Audit event should be recorded.
- Daily register should be generated as an A4 landscape PDF and remain printable/shareable.
- Register content preference: omit arrival time, consultation start time and status; include location/place and full mobile number.
- UPI and cash collection should be represented accurately; receptionist verifies UPI payment on arrival.

## 6. Multi-hospital deployment model

Each hospital requires its own:
1. Cloudflare account and dedicated Worker.
2. D1 database with required migrations applied.
3. Worker environment/secrets, including its own Google OAuth client ID/secret, redirect URI, session signing secret and Drive token encryption key.
4. Google OAuth consent/client configuration and its own Google Drive connection.
5. Owner bootstrap/invitation setup for that hospital.

- The Android APK cannot create Cloudflare resources inside a hospital owner's account automatically. The hospital owner must authorize/configure their resources.
- The common APK must never be compiled with one hospital's private Worker URL or credentials.
- Deployment guide previously identified: `docs/MULTI_HOSPITAL_CLOUDFLARE_SETUP.md`.
- Verify guide and current backend code before provisioning another clinic.

## 7. Previous implementation and verification snapshots

### 3 December 2026 handover snapshot
The earlier project memory recorded:
- Source commit at that time: `6433b7cb35ea98ca9ead451cb1873a007da59637`.
- Central hospital Worker URL removed from common APK build workflow.
- First-launch server setup starts with a blank Worker address field.
- Setup checks Worker health response, including `singleHospitalMode: true`, and security/bootstrap readiness; shared Workers are rejected.
- Backend tests covered the dedicated-hospital health flag and separate Workers with different Google OAuth clients, callback URIs, Drive token stores and OAuth state isolation.
- Multi-hospital setup guide updated with per-hospital OAuth configuration and callback instructions.
- Historical CI run `47051056250`: Android unit tests and backend/PWA tests passed; Cloudflare deployment reported successful.
- Historical APK workflow run `47051056208`: debug APK job succeeded; permanent-key release job was skipped because GitHub Actions signing secrets were not configured.
- Historical debug APK was explicitly **not** a final permanent-key production release.

### 5 December 2026 work snapshot
Recent chat context records:
- User requested a correction for doctor future appointment dates/location/schedule not persisting after closing and reopening the app. User later confirmed the saving issue was done.
- User requested additional Settings changes.
- Work was underway on the doctor appointment PWA/backend and Android app.
- Prior assistant context says changes were attempted on `main` and `deploy/hospital-api`:
  - remove staff password-reset code UI/API routes;
  - keep patient booking independent of chamber/consultation confirmation;
  - block booking for Hospital Closed, doctor Out of Town, leave/holiday;
  - five-day booking window in PWA, Android and backend.
- PWA/backend deployments were reported successful and backend tests passed in the prior conversation, but re-check live deployment and current code before treating this as final.
- APK build and final Android CI were still running at the last known check:
  - APK workflow run `47546046411`
  - CI workflow run `47546046427`
- Do not assume either run passed. Re-check GitHub Actions.
- User asked for installation from `C:\Users\Administrator\Desktop\app-debug.apk` using platform-tools in `C:\Users\Administrator\Downloads\platform-tools`.
- User also asked for a server link. Confirm which current deployed URL is intended before providing it; previously used PWA URL and Worker URL are recorded at the top but must be verified as current.

## 8. APK signing and release safety

The 3 December handover recorded:
- A permanent upload keystore and private backup archive had been prepared.
- The backup archive was named `DOCTOR-APPOINTMENT-SIGNING-KEY-BACKUP.zip`.
- Required GitHub Actions repository secrets:
  - `ANDROID_KEYSTORE_BASE64`
  - `ANDROID_KEYSTORE_PASSWORD`
  - `ANDROID_KEY_PASSWORD`
- These secrets must be added in GitHub repository Settings → Secrets and variables → Actions. Do not claim they are configured unless verified.
- Signing alias recorded in Gradle configuration: `upload`.
- Do not expose passwords, keystore bytes or private signing material.
- After signing secrets are configured, run the permanent-key release workflow and verify the APK signer certificate SHA-256 before calling it the final release.
- A debug-signed APK is not the final production APK.
- Previous memory said connected GitHub actions could not create repository Actions secrets or dispatch the manual workflow; re-check available capabilities before repeating that limitation.

## 9. Remaining engineering checks

Before declaring production complete:
1. Inspect latest commit on `main` and any deployment branches.
2. Inspect newest CI/deploy and APK workflow runs; verify each job and artifact separately.
3. For failures, inspect the exact failed job/log, fix root cause and commit.
4. Confirm Android compilation and APK artifact correspond to the latest source commit.
5. Confirm backend tests pass with all required D1 migrations applied.
6. Confirm Cloudflare deployment and D1 migration succeeded before saying a feature is live.
7. Audit Android local persistence (SharedPreferences, DataStore, files, caches, pending uploads, credentials, queue logs, PDFs and receipts) for hospital-specific partitioning. Preserve existing user data.
8. Audit every API client/direct network call to ensure all requests use the selected Worker URL; no hidden central endpoint fallback.
9. Recheck PDF/receipt storage paths and FileProvider paths for hospital-specific partitioning.
10. Review PWA browser storage and booking/QR links to confirm they remain scoped to the selected Worker.
11. Review per-hospital deployment guide: migrations, Worker variables, secrets, OAuth callback, allowed origins and app base URL.
12. Test booking closure/reopening for hospital closure, doctor out-of-town and future availability.
13. Test persistence by saving future dates/location/schedule, force-closing/reopening Android and verifying the saved values remain.
14. Test the invitation-code clinic claim flow independently from staff password-reset behavior.
15. Perform two-hospital isolation testing using separate Workers and separate Drive accounts before claiming full end-to-end isolation.
16. Build permanent-key signed APK/AAB and verify signer certificate SHA-256.
17. Update this memory file after every meaningful requirement change, fix, deployment, test result or release.

## 10. Safety, privacy and continuity rules

- Never commit credentials, bootstrap secrets, invitation codes, signing-key material, OAuth secrets or refresh tokens.
- Never put the actual `BOOTSTRAP_SETUP_SECRET` or a live one-time clinic invitation code in this memory file.
- Do not delete or clear existing clinic data to solve setup issues.
- Do not ask the user to uninstall an existing app unless data is safely backed up and signing/upgrade implications are explained.
- Do not claim a deployment, test, APK build or feature is successful without checking the relevant evidence.
- Distinguish historical status from current status.
- Keep clinic invitation/onboarding distinct from staff password reset.
- Continue implementation directly in `aisree12/DOCTOR-VISIT`, branch `main`, wherever supported; inspect branch heads before writing.
- The user prefers direct progress and simple install instructions, not lengthy instructions requiring them to edit source code.

---

## 11. Memory update log

- **3 December 2026:** Earlier handover memory captured multi-hospital architecture, app behavior, release-signing requirements and remaining checks.
- **5 December 2026:** Added first-time clinic invitation-code generation flow; clarified that `BOOTSTRAP_SETUP_SECRET` is not the invitation code; distinguished clinic invitation from the staff reset code; added the user's confirmation that future-date persistence was fixed; recorded the latest known CI/APK run IDs and pending verification tasks.

**Update this file whenever subsequent work changes requirements or verifies a new implementation/deployment/build state.**
