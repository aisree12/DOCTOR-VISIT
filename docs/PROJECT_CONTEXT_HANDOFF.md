# DOCTOR APPOINTMENT — Complete Project Memory & Handover
Last updated: 3 December 2026

This document is the long-term handover note for future ChatGPT discussions and development work. Keep it updated whenever important requirements, architecture, deployment settings, or project status change.

## 1. Project identity

- App name: **DOCTOR APPOINTMENT**
- GitHub repository: https://github.com/aisree12/DOCTOR-VISIT
- GitHub owner/account: `aisree12`
- Main branch: `main`
- Developer branding: **SVANAM SOFTS**
- Website/credit: `www.svanamsofts.com` — Vijayapura
- Main product: clinic/hospital appointment registration and live queue management for doctors and receptionists.
- Target environment: Android app plus public clinic-facing web/PWA and shared backend.
- User is a complete beginner and prefers requirements expressed in plain language; assistant should make direct repository changes when connected, rather than asking the user to type code or run local build commands.

## 2. Working preferences and constraints

- Prefer free-tier infrastructure and avoid paid services unless the user explicitly approves.
- Do not require Google login for ordinary clinic operation.
- Do not ask the user to reveal passwords, API tokens, signing keys, or other secrets in chat.
- Android builds should be produced by GitHub Actions. Do not ask the user to install Gradle or build locally.
- Prefer direct commits to `main` when appropriate; avoid unnecessary pull requests.
- Keep the user informed in short, plain-language updates.
- User has said to keep progressing without repeatedly stopping for approval on routine implementation decisions.
- Distinguish clearly between code committed, tests passed, backend deployed, and APK built. Never claim one proves another.
- Do not expose secret values in documentation, logs, or chat.

## 3. Product roles and clinic workflow

### Doctor
- Doctor is the primary clinic administrator.
- Doctor controls clinic settings and can delegate selected permissions to receptionist/staff.
- Some settings are intentionally left to the doctor to configure inside the app.
- Doctor dashboard must reflect shared live clinic data.

### Receptionist
- Receptionist registers patients and manages the daily queue.
- Receptionist assigns queue number and appointment time; patients do not select their own time slots.
- Receptionist and doctor must see updates from the same clinic data, not separate independent queues.
- Both doctor and receptionist should be able to mark a patient as returned after missing their turn, where permissions allow.

### Patient and queue
- Patient is registered by clinic staff.
- Queue number is assigned by staff.
- Consultation timer starts only when doctor taps **Start Consultation**.
- Starting a consultation should alert the next three eligible waiting patients.
- Avoid duplicate turn alerts.
- The Kannada alert text is:
  - Short: “ನಿಮ್ಮ ಸರದಿ ಬರಲಿದೆ, ಸಿದ್ಧರಾಗಿ ಇರಿ.”
  - Longer: “ನಿಮ್ಮ ಸರದಿ ಬರಲಿದೆ, ಸಿದ್ಧರಾಗಿ ಇರಿ. ದಯವಿಟ್ಟು ವೈದ್ಯರ ಕೊಠಡಿಯ ಹತ್ತಿರ ಕಾಯಿರಿ.”

## 4. Missed-turn / absent patient return feature

### Required behaviour
1. If a patient's turn arrives and they are absent, staff can mark the patient **ABSENT / on hold**.
2. The patient remains available in the missed-turn/hold list.
3. When the patient later returns to the clinic, doctor or receptionist can tap **Returned — priority**.
4. The patient returns to **WAITING** and receives priority at the top of the eligible waiting queue.
5. The patient must not interrupt a consultation already in progress.
6. Preserve the patient's original queue token.
7. Record an audit event named `PATIENT_RETURNED_PRIORITY`.
8. This is a missed-turn return priority, not the same thing as emergency priority.
9. Both doctor and receptionist screens must update from the shared backend so both see the same state.

### Implementation notes
- Database migration: `backend/migrations/0008_priority_return_queue.sql`
- Adds `queue_entries.is_priority_return` with default 0 and an index for clinic/doctor/date/status/priority.
- Queue sorting places priority-return patients first, then emergency priority, then queue number.
- Backend action: `MARK_RETURNED_PRIORITY`; only valid for an appointment currently marked `ABSENT`.
- Android model includes `isPriorityReturn`.
- Repository/view-model/screen wiring exists for local and live repository implementations.
- Doctor dashboard includes a missed-turn hold list and **Returned — priority** action.
- Receptionist dashboard has matching callback/UI support.
- Backend tests must apply migration 0008 in their test database setup.

## 5. Daily register / PDF requirements

The daily hospital register PDF should:
- Include patient name, full mobile number, and place.
- Remove unnecessary columns previously identified:
  - Arrival time
  - Consultation start time
  - Status
- Keep the layout practical for printing and daily clinic record keeping.
- App name shown to users must be **DOCTOR APPOINTMENT**, not the old working title **SMART QUEUE**.

## 6. Architecture and infrastructure

### Repository layout (known areas)
- Android app: `app/`
- Backend Cloudflare Worker: `backend/src/worker.mjs`
- Backend queue engine: `backend/src/queueEngine.mjs`
- Backend migrations: `backend/migrations/`
- Backend tests: `backend/tests/worker.test.mjs`
- GitHub Actions: `.github/workflows/`

### Public services (last known configuration)
- Public PWA: https://doctor-appointments-pwa.pages.dev
- Worker API: https://doctor-appointments-api.shrishailpujeri369.workers.dev
- Cloudflare D1 database: `doctor-appointments-db`
- Worker config: `backend/wrangler.toml`
- Cloudflare Pages deployment should use the PWA project above.
- Known environment variables:
  - `ALLOWED_ORIGINS=https://doctor-appointments-pwa.pages.dev`
  - `APP_BASE_URL=https://doctor-appointments-pwa.pages.dev`
  - `D1_SOFT_ROW_WARNING_THRESHOLD=400000`
- Secret names configured previously (values must remain secret):
  - `BOOTSTRAP_SETUP_SECRET`
  - `DRIVE_TOKEN_ENCRYPTION_KEY`
  - `SESSION_SIGNING_SECRET`
- A previous health response showed:
  - `ok: true`
  - service: `doctor-appointments-api`
  - `securityConfigurationReady: true`
  - `bootstrapSetupReady: true`
  - `driveOAuthConfigured: false`
- The health response was observed on 2 December 2026. Recheck current health before relying on it.
- Google Drive OAuth was not configured at that time; do not assume it is required for ordinary queue operations.

### Important deployment caution
- The active CI/deploy workflow is `.github/workflows/ci-deploy.yml` (verify exact current filename and configuration before editing).
- It historically applied migrations on deploy only when repository variable `ENABLE_CLOUDFLARE_DEPLOY` was set to `true`.
- It uses `backend/wrangler.toml`, D1 database `doctor-appointments-db`, and migrations directory `migrations`.
- An older workflow `.github/workflows/apply-d1-migrations.yml` was known to reference an obsolete database name `doctor-appointment-db`. Do not use that stale workflow without verifying and correcting it.
- Verify migration/deployment job success before claiming the live Worker database contains a new migration.

## 7. Clinic registration and invitation code

- Clinic registration page previously displayed fields for invitation code, clinic/hospital name, place/city, clinic mobile number, doctor/owner full name, username, and password (minimum 8 characters).
- Owner invitation code is intended for initial clinic registration, not recurring weekly entry.
- A previously explained expiry was seven days from invitation creation and the code is single-use; after registration, the clinic should not need a new invitation every seven days.
- Do not ask the user to paste passwords or secret codes into chat.
- Public clinic page and private owner invitation page were previously:
  - Public: https://doctor-appointments-pwa.pages.dev
  - Owner page: https://doctor-appointments-pwa.pages.dev/?owner=1

## 8. Git history and feature commits known from the priority-return work

The following commits were recorded during the implementation sequence (verify current repository history before assuming ordering or branch head):
- `66314b7c38014c6b77f0c38e5c9bb45a61f02605` — Add migration
- `5d0c6e880e2f5400787b06761145996bfce62b31` — Add priority-return state to appointment model
- `34a4aece13d33cc9495cbafb43257bd61c4afdc3` — Add patient return-to-queue repository action
- `d964d1b7d29bcfba212ed655b6661dd59d87f45b` — Implement local priority return queue action
- `f5da9f177c71eeb2925e5b7faf97a2aa40488bdf` — Sync priority return action with live clinic backend
- `578c567372a5f1edef96bfaaec5a118873aaf306` — Expose patient priority return action to clinic screens
- `700ee117180ff22117bcffe9f07c53c4dc4176b9` — Show absent patients with priority-return action
- `a3197cf72918e6593f646a734e12a75433e27f9b` — Connect priority-return control to doctor dashboard
- `dbf4fe7995f2c2426cf974863675319c665e2db8` — Place returning missed-turn patients first in active queue
- `05778684ec79f25cb11ea2e91f4fca75cb0f095a` — Display priority-return patients first in doctor queue
- `9bd52d926ef02f6d335234090b2aa5d45aa392c7` — Build workflow display name change
- `842fe0be47ab17d605d57ea4e58a312213a1aa2a` — Include priority-return migration in backend test database

## 9. Last known GitHub Actions state — 2 December 2026

This is a historical snapshot, not a claim about current status. Recheck GitHub Actions before making any release/deployment decision.

- APK build run `46949222540` succeeded for commit `9bd52d926e...`.
- Artifact name: `doctor-appointments-live-apk`.
- Artifact ID: `15643303301`.
- Artifact size: 22,147,962 bytes (about 21.1 MB).
- Artifact expiry: 9 December 2026 at 19:16:15 UTC.
- Artifact SHA-256: `37f47857e45728f93749468ad9a9886626e5c69bcac3bcd865fbdd1cfc893d5f`.
- Run URL: https://github.com/aisree12/DOCTOR-VISIT/actions/runs/46949222540
- The APK came from an earlier commit and was not considered the final verified APK for the newest source.
- Backend CI run `46949222517` failed because the test database setup did not apply migration 0008.
- A fix was committed as `842fe0be47ab17d605d57ea4e58a312213a1aa2a` to apply migration 0008 in backend tests.
- An older Android build failure was due to receptionist callback wiring in an earlier snapshot. The current source at that point contained the callback in both `ReceptionDashboardScreen` and `ReceptionQueueSection`; later APK build passed on an earlier commit.
- Latest runs seen at the time:
  - CI/deploy run `46950006599` — queued
  - APK run `46950006655` — queued
- Do not assume these runs eventually passed. Check their current status and logs.
- Successful Android APK build, passing backend CI, and successful live deployment are three separate checks.

## 10. Next work checklist

1. Inspect the latest commit on `main`.
2. Inspect the newest GitHub Actions CI/deploy run and APK build run.
3. If any run failed, inspect the exact failed job and log, fix the root cause, and commit the fix.
4. Confirm Android compilation and APK artifact creation on the latest source.
5. Confirm backend tests pass with migration 0008 applied.
6. Confirm Cloudflare deployment and D1 migration succeeded before saying the shared queue feature is live.
7. Test the same clinic on doctor and receptionist views:
   - register a patient;
   - mark the patient absent when their turn arrives;
   - verify the patient appears in the hold list;
   - mark the patient returned from receptionist view;
   - verify doctor view updates;
   - repeat in the reverse direction;
   - verify priority-return patient appears ahead of ordinary waiting patients but does not interrupt an active consultation;
   - verify original token remains unchanged;
   - verify audit event is recorded.
8. Download the latest successful APK artifact, extract the APK from the ZIP, and provide clear installation guidance.
9. Continue updating this memory file whenever major requirements, technical decisions, deployment details, or verified statuses change.

## 11. Safety and privacy notes

- Never store actual passwords, invitation codes, signing keys, API tokens, encryption keys, or secret values in this document.
- It is acceptable to record secret *names* and where they are configured, but never their values.
- Do not put patient names, phone numbers, medical details, or clinic records into this project memory.
- This is a software project handover document, not a patient database backup.

## 12. How to resume in a future discussion

Start by reading this file from the repository:
`docs/PROJECT_CONTEXT_HANDOFF.md`

Then inspect the current repository state and latest GitHub Actions runs. Treat the code and current Actions status as authoritative over historical notes in this document. Ask the user only if an essential product decision is genuinely missing; otherwise continue implementation and explain progress in simple terms.
