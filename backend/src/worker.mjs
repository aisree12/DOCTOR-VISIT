import {
  hashPassword,
  randomHex,
  randomToken,
  sha256Hex,
  verifyPassword
} from './crypto.mjs';
import {
  buildDriveConnectUrl,
  exchangeCodeAndConnectDrive,
  isDriveOAuthConfigured,
  revokeDriveConnection,
  uploadDailyRegisterPdfToHospitalDrive,
  verifyDriveOAuthState
} from './driveClient.mjs';
import {
  ARRIVAL_WINDOWS,
  KANNADA_QUEUE_ALERT_MESSAGE,
  checkAvailabilityForBooking,
  formatBookingReference,
  recalculateQueueEstimates,
  selectNextEligiblePatients
} from './queueEngine.mjs';

export function createWorkerHandler({ fetchImpl = fetch } = {}) {
  return {
    async fetch(request, env) {
      const runtimeEnv = normalizeEnv(env);
      const url = new URL(request.url);
      const method = request.method.toUpperCase();

      if (method === 'OPTIONS') {
        return handleCorsPreflight(request, runtimeEnv);
      }

      try {
        const db = runtimeEnv.DB;
        if (!db) {
          return jsonResponse({ error: 'D1 database binding DB is not configured' }, 500, request, runtimeEnv);
        }

        // Public Health & Config Status
        if (url.pathname === '/api/health' && method === 'GET') {
          return jsonResponse({
            ok: true,
            service: 'doctor-appointments-api',
            driveOAuthConfigured: isDriveOAuthConfigured(runtimeEnv),
            singleHospitalMode: runtimeEnv.SINGLE_HOSPITAL_MODE === 'true',
            securityConfigurationReady: Boolean(runtimeEnv.SESSION_SIGNING_SECRET && runtimeEnv.DRIVE_TOKEN_ENCRYPTION_KEY),
            bootstrapSetupReady: Boolean(runtimeEnv.BOOTSTRAP_SETUP_SECRET && String(runtimeEnv.BOOTSTRAP_SETUP_SECRET).length >= 24),
            timestamp: new Date().toISOString()
          }, 200, request, runtimeEnv);
        }

        if (!runtimeEnv.SESSION_SIGNING_SECRET || !runtimeEnv.DRIVE_TOKEN_ENCRYPTION_KEY) {
          return jsonResponse({ error: 'Server security secrets are not configured. Contact the clinic administrator.' }, 503, request, runtimeEnv);
        }

        // Google Drive OAuth Callback (Browser redirect from Google)
        if (url.pathname === '/api/oauth/google-drive/callback' && method === 'GET') {
          return handleDriveOAuthCallback(url, db, runtimeEnv, fetchImpl);
        }

        // Auth Endpoints
        if (url.pathname === '/api/auth/bootstrap-status' && method === 'GET') {
          const hospitalId = url.searchParams.get('hospitalId') || 'hosp_vijayapura_01';
          const countRow = await db
            .prepare('SELECT COUNT(*) AS cnt FROM staff_users WHERE hospital_id = ?')
            .bind(hospitalId)
            .first();
          return jsonResponse({
            hospitalId,
            adminClaimRequired: Number(countRow?.cnt || 0) === 0
          }, 200, request, runtimeEnv);
        }

        if (url.pathname === '/api/owner/registration-codes' && method === 'POST') {
          return handleCreateRegistrationCode(request, db, runtimeEnv);
        }
        if (url.pathname === '/api/auth/register-clinic' && method === 'POST') {
          return handleRegisterClinic(request, db, runtimeEnv);
        }
        if (url.pathname === '/api/auth/bootstrap-admin' && method === 'POST') {
          return handleBootstrapAdmin(request, db, runtimeEnv);
        }
        if (url.pathname === '/api/auth/login' && method === 'POST') {
          return handleLogin(request, db, runtimeEnv);
        }
        if (url.pathname === '/api/auth/logout' && method === 'POST') {
          return handleLogout(request, db, runtimeEnv);
        }

        // Public Patient Endpoints (No account or OTP required)
        if (url.pathname === '/api/public/hospitals' && method === 'GET') {
          return handleListPublicHospitals(request, url, db, runtimeEnv);
        }
        if (url.pathname === '/api/public/bookings' && method === 'POST') {
          return handleCreateBooking(request, db, runtimeEnv, false);
        }
        if (url.pathname === '/api/public/bookings/claim-queue' && method === 'POST') {
          return handleClaimPublicQueueNumber(request, db, runtimeEnv);
        }
        if (url.pathname === '/api/public/queue/lookup' && method === 'GET') {
          return handlePublicQueueLookup(request, url, db, runtimeEnv);
        }
        if (url.pathname === '/api/public/live-status' && method === 'GET') {
          return handlePublicLiveStatus(request, url, db, runtimeEnv);
        }
        if (url.pathname === '/api/public/qr/verify' && method === 'GET') {
          return handlePublicQrVerify(request, url, db, runtimeEnv);
        }
        if (url.pathname === '/api/public/alerts/ack' && method === 'POST') {
          return handlePublicAckAlert(request, db, runtimeEnv);
        }

        // All routes below require authenticated Staff Session
        const session = await requireStaffSession(request, db);
        if (!session) {
          return jsonResponse({ error: 'Authentication required or session expired' }, 401, request, runtimeEnv);
        }

        // Receptionist-only QR verification returns patient details only inside the authenticated hospital session.
        if (url.pathname === '/api/staff/qr/verify' && method === 'GET') {
          if (session.role_code !== 'RECEPTIONIST' && session.role_code !== 'ADMIN') {
            return jsonResponse({ error: 'Receptionist or administrator access required' }, 403, request, runtimeEnv);
          }
          return handleStaffQrVerify(request, url, db, runtimeEnv, session);
        }
        if (url.pathname === '/api/staff/qr/check-in' && method === 'POST') {
          if (session.role_code !== 'RECEPTIONIST' && session.role_code !== 'ADMIN') {
            return jsonResponse({ error: 'Receptionist or administrator access required' }, 403, request, runtimeEnv);
          }
          return handleStaffQrCheckIn(request, db, runtimeEnv, session);
        }
        // Staff Dashboard (Hospital-isolated)
        if (url.pathname === '/api/staff/dashboard' && method === 'GET') {
          return handleStaffDashboard(request, url, db, runtimeEnv, session);
        }

        // Staff Counter Booking / Walk-in (Joins same queue)
        if (url.pathname === '/api/staff/bookings' && method === 'POST') {
          return handleCreateBooking(request, db, runtimeEnv, true, session);
        }

        // Queue Operations (Start, Complete, Absent, Cancel, Emergency Priority)
        const queueMatch = url.pathname.match(/^\/api\/staff\/queue\/([^/]+)\/status$/);
        if (queueMatch && method === 'POST') {
          return handleQueueStatusAction(request, db, runtimeEnv, session, decodeURIComponent(queueMatch[1]));
        }

        // Staff Issue / Modify Queue Number & Appointment Timing
        const timingMatch = url.pathname.match(/^\/api\/staff\/queue\/([^/]+)\/timing$/);
        if (timingMatch && method === 'POST') {
          return handleUpdateQueueTiming(request, db, runtimeEnv, session, decodeURIComponent(timingMatch[1]));
        }

        // Doctor Location, Chamber, Break, Extend Hours
        if (url.pathname === '/api/staff/doctor/status' && method === 'POST') {
          return handleUpdateDoctorStatus(request, db, runtimeEnv, session);
        }

        // Doctor Schedule Visibility ON/OFF & Availability Ranges
        if (url.pathname === '/api/staff/doctor/availability' && method === 'POST') {
          return handleSetDoctorAvailability(request, db, runtimeEnv, session);
        }

        // Payment Recording & Verification
        const payMatch = url.pathname.match(/^\/api\/staff\/payments\/([^/]+)$/);
        if (payMatch && method === 'POST') {
          return handleUpdatePayment(request, db, runtimeEnv, session, decodeURIComponent(payMatch[1]));
        }

        // Idempotent Daily Register Closing
        if (url.pathname === '/api/staff/register/close' && method === 'POST') {
          return handleCloseDailyRegister(request, db, runtimeEnv, session, fetchImpl);
        }

        // Admin Routes (Strictly ADMIN role within same hospital)
        if (url.pathname.startsWith('/api/admin/')) {
          if (session.role_code !== 'ADMIN') {
            return jsonResponse({ error: 'Hospital administrator role required' }, 403, request, runtimeEnv);
          }
          if (url.pathname === '/api/admin/staff' && method === 'POST') {
            return handleCreateStaffAccount(request, db, runtimeEnv, session);
          }
          if (url.pathname === '/api/admin/staff/permissions' && method === 'POST') {
            return handleUpdateStaffPermissions(request, db, runtimeEnv, session);
          }
          if (url.pathname === '/api/admin/hospital' && method === 'PUT') {
            return handleUpdateHospitalSettings(request, db, runtimeEnv, session);
          }
          if (url.pathname === '/api/admin/doctor' && method === 'PUT') {
            return handleUpdateDoctorProfile(request, db, runtimeEnv, session);
          }
          if (url.pathname === '/api/admin/drive/connect-url' && method === 'GET') {
            const res = await buildDriveConnectUrl(runtimeEnv, {
              hospitalId: session.hospital_id,
              staffUserId: session.staff_user_id
            });
            return jsonResponse(res, 200, request, runtimeEnv);
          }
          if (url.pathname === '/api/admin/drive/upload-register' && method === 'POST') {
            return handleRetryDriveUpload(request, db, runtimeEnv, session, fetchImpl);
          }
          if (url.pathname === '/api/admin/drive/disconnect' && method === 'POST') {
            return handleDisconnectDrive(request, db, runtimeEnv, session, fetchImpl);
          }
          if (url.pathname === '/api/admin/usage' && method === 'GET') {
            return handleGetUsageMetrics(request, db, runtimeEnv, session);
          }
        }

        return jsonResponse({ error: 'Route not found' }, 404, request, runtimeEnv);
      } catch (err) {
        return jsonResponse(
          { error: err?.message || 'Internal server error' },
          500,
          request,
          runtimeEnv
        );
      }
    }
  };
}

export default createWorkerHandler();

function indiaOperatingDate(env = {}) {
  if (env.NODE_ENV === 'test' && /^\d{4}-\d{2}-\d{2}$/.test(String(env.TEST_OPERATING_DATE || ''))) return String(env.TEST_OPERATING_DATE);
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Kolkata', year: 'numeric', month: '2-digit', day: '2-digit'
  }).format(new Date());
}

function indiaClockMinutes() {
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Asia/Kolkata', hour: '2-digit', minute: '2-digit', hourCycle: 'h23'
  }).formatToParts(new Date());
  const hour = Number(parts.find((part) => part.type === 'hour')?.value || 0);
  const minute = Number(parts.find((part) => part.type === 'minute')?.value || 0);
  return hour * 60 + minute;
}

function operatingDayOfWeek(dateIso) {
  const [year, month, day] = dateIso.split('-').map(Number);
  return new Date(Date.UTC(year, month - 1, day)).getUTCDay();
}

function legacyArrivalWindowForSession(startMinutes) {
  if (startMinutes < 12 * 60) return 'MORNING_LATE';
  if (startMinutes < 18 * 60) return 'EVENING_EARLY';
  return 'EVENING_LATE';
}

async function selectDoctorSession(db, hospitalId, doctorId, operatingDate, fallbackSessionName = 'Clinic session', avgConsultMinutes = 12, env = {}) {
  const dayOfWeek = operatingDayOfWeek(operatingDate);
  const result = await db.prepare(
    'SELECT id, session_name, start_minutes, end_minutes FROM doctor_schedules ' +
    'WHERE hospital_id = ? AND doctor_id = ? AND day_of_week = ? AND active = 1 ' +
    'ORDER BY start_minutes ASC'
  ).bind(hospitalId, doctorId, dayOfWeek).all();
  const sessions = result.results || [];
  if (!sessions.length) {
    // Sunday is a clinic holiday by default. A receptionist/doctor may explicitly
    // mark one Sunday as a working day using a visible, non-holiday date override.
    if (dayOfWeek === 0) {
      const sundayOverride = await db.prepare(
        'SELECT schedule_visible, is_holiday_or_leave FROM doctor_availability ' +
        'WHERE hospital_id = ? AND doctor_id = ? AND operating_date <= ? AND end_date >= ? ' +
        "AND blocked_reason = 'Receptionist marked Sunday as working' " +
        'ORDER BY updated_at DESC LIMIT 1'
      ).bind(hospitalId, doctorId, operatingDate, operatingDate).first();
      if (!sundayOverride ||
          Number(sundayOverride.schedule_visible) !== 1 ||
          Number(sundayOverride.is_holiday_or_leave) === 1) {
        return null;
      }
    }
    const fallback = { id: `legacy-${dayOfWeek}`, session_name: fallbackSessionName, start_minutes: 540, end_minutes: 780 };
    const now = env.NODE_ENV === 'test' ? -1 : (operatingDate === indiaOperatingDate(env) ? indiaClockMinutes() : -1);
    return Number(fallback.end_minutes) > now ? fallback : null;
  }

  const today = indiaOperatingDate(env);
  const nowMinutes = env.NODE_ENV === 'test' ? -1 : (operatingDate === today ? indiaClockMinutes() : -1);
  for (const session of sessions) {
    const start = Number(session.start_minutes);
    const end = Number(session.end_minutes);
    if (end <= nowMinutes) continue;

    const effectiveStart = Math.max(start, nowMinutes);
    const remainingMinutes = Math.max(0, end - effectiveStart);
    const capacity = Math.max(1, Math.floor(remainingMinutes / Math.max(1, Number(avgConsultMinutes || 12))));
    let bookedCount = 0;
    try {
      const count = await db.prepare(
        'SELECT COUNT(*) AS total FROM appointments WHERE hospital_id = ? AND doctor_id = ? AND operating_date = ? AND session_id = ?'
      ).bind(hospitalId, doctorId, operatingDate, String(session.id)).first();
      bookedCount = Number(count?.total || 0);
    } catch (schemaError) {
      if (!String(schemaError?.message || '').includes('session_id')) throw schemaError;
      const legacyWindow = legacyArrivalWindowForSession(start);
      const count = await db.prepare(
        'SELECT COUNT(*) AS total FROM appointments WHERE hospital_id = ? AND doctor_id = ? AND operating_date = ? AND arrival_window = ?'
      ).bind(hospitalId, doctorId, operatingDate, legacyWindow).first();
      bookedCount = Number(count?.total || 0);
    }

    if (bookedCount < capacity) return session;
  }
  return null;
}

function normalizeEnv(env = {}) {
  return {
    ...env,
    SESSION_SIGNING_SECRET: env.SESSION_SIGNING_SECRET || '',
    DRIVE_TOKEN_ENCRYPTION_KEY: env.DRIVE_TOKEN_ENCRYPTION_KEY || ''
  };
}

function getClientIp(request) {
  return request.headers.get('CF-Connecting-IP') || request.headers.get('X-Forwarded-For') || 'local';
}

async function enforceRateLimit(db, bucketKey, maxRequests, windowMs) {
  const now = Date.now();
  const row = await db
    .prepare('SELECT window_start_ms, request_count FROM rate_limits WHERE bucket_key = ?')
    .bind(bucketKey)
    .first();

  if (!row || now - Number(row.window_start_ms) > windowMs) {
    await db
      .prepare(
        'INSERT INTO rate_limits (bucket_key, window_start_ms, request_count) VALUES (?, ?, 1) ' +
        'ON CONFLICT(bucket_key) DO UPDATE SET window_start_ms = excluded.window_start_ms, request_count = 1'
      )
      .bind(bucketKey, now)
      .run();
    return true;
  }

  if (Number(row.request_count) >= maxRequests) {
    return false;
  }

  await db
    .prepare('UPDATE rate_limits SET request_count = request_count + 1 WHERE bucket_key = ?')
    .bind(bucketKey)
    .run();
  return true;
}

async function handleCreateRegistrationCode(request, db, env) {
  if (env.SINGLE_HOSPITAL_MODE === 'true') {
    const existing = await db.prepare('SELECT COUNT(*) AS cnt FROM hospitals').first();
    if (Number(existing?.cnt || 0) > 0) {
      return jsonResponse({ error: 'This Worker is already assigned to a hospital. Use a separate Worker and database for another hospital.' }, 409, request, env);
    }
    const activeCode = await db.prepare(
      'SELECT COUNT(*) AS cnt FROM clinic_registration_codes WHERE used_at IS NULL AND expires_at > ?'
    ).bind(new Date().toISOString()).first();
    if (Number(activeCode?.cnt || 0) > 0) {
      return jsonResponse({ error: 'An active invitation code already exists for this hospital setup.' }, 409, request, env);
    }
  }
  const ip = getClientIp(request);
  if (!(await enforceRateLimit(db, `registration-code-owner:${ip}`, 5, 60_000))) {
    return jsonResponse({ error: 'Too many code-generation requests. Try again shortly.' }, 429, request, env);
  }
  const configured = String(env.BOOTSTRAP_SETUP_SECRET || '');
  const provided = request.headers.get('X-Bootstrap-Secret') || '';
  if (configured.length < 24 || !constantTimeSecretEqual(provided, configured)) {
    return jsonResponse({ error: 'Owner authorization failed.' }, 403, request, env);
  }
  const body = await parseJson(request);
  const expiresInDays = Math.min(30, Math.max(1, Number(body.expiresInDays || 7)));
  const code = `DAP-${randomHex(8).toUpperCase()}`;
  const codeHash = await sha256Hex(code);
  const now = new Date();
  const expiresAt = new Date(now.getTime() + expiresInDays * 24 * 60 * 60 * 1000).toISOString();
  await db.prepare(
    'INSERT INTO clinic_registration_codes (id, code_hash, created_at, expires_at) VALUES (?, ?, ?, ?)'
  ).bind(`reg_${randomHex(8)}`, codeHash, now.toISOString(), expiresAt).run();
  return jsonResponse({ code, expiresAt, expiresInDays, message: 'Share this code with one doctor. It will be shown only once.' }, 201, request, env);
}

function constantTimeSecretEqual(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string' || a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i += 1) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

async function handleRegisterClinic(request, db, env) {
  const ip = getClientIp(request);
  if (!(await enforceRateLimit(db, `clinic-registration:${ip}`, 5, 60_000))) {
    return jsonResponse({ error: 'Too many registration attempts. Try again shortly.' }, 429, request, env);
  }
  const body = await parseJson(request);
  const code = String(body.code || '').trim().toUpperCase();
  const clinicName = String(body.clinicName || '').trim();
  const branchPlace = String(body.branchPlace || '').trim();
  const contactNumber = String(body.contactNumber || '').trim();
  const username = String(body.username || '').trim().toLowerCase();
  const fullName = String(body.fullName || '').trim();
  const password = String(body.password || '');
  if (!/^DAP-[A-Z0-9]{10,16}$/.test(code) || clinicName.length < 2 || branchPlace.length < 2 ||
      !/^[+0-9() -]{7,20}$/.test(contactNumber) || username.length < 3 ||
      fullName.length < 2 || password.length < 8) {
    return jsonResponse({ error: 'Enter a valid invitation code, clinic name, place, mobile number, username, doctor name, and password (at least 8 characters).' }, 400, request, env);
  }

  if (env.SINGLE_HOSPITAL_MODE === 'true') {
    const existing = await db.prepare('SELECT COUNT(*) AS cnt FROM hospitals').first();
    if (Number(existing?.cnt || 0) > 0) {
      return jsonResponse({ error: 'This Worker is already assigned to a hospital. Use a separate Worker and database for another hospital.' }, 409, request, env);
    }
  }

  const codeHash = await sha256Hex(code);
  const invite = await db.prepare(
    'SELECT id FROM clinic_registration_codes WHERE code_hash = ? AND used_at IS NULL AND expires_at > ?'
  ).bind(codeHash, new Date().toISOString()).first();
  if (!invite) return jsonResponse({ error: 'Invitation code is invalid, expired, or already used.' }, 403, request, env);

  const hospitalId = `hosp_${randomHex(10)}`;
  const doctorId = `doc_${randomHex(10)}`;
  const branchId = `branch_${randomHex(10)}`;
  const locationId = `loc_${randomHex(10)}`;
  const staffId = `staff_${randomHex(10)}`;
  const now = new Date().toISOString();
  const appBaseUrl = String(env.APP_BASE_URL || '').trim().replace(/\/+$/, '');
  const workerBaseUrl = new URL(request.url).origin;
  const bookingLink = appBaseUrl
    ? `${appBaseUrl}/?api=${encodeURIComponent(workerBaseUrl)}&hospital=${encodeURIComponent(hospitalId)}`
    : `pending-${hospitalId}`;
  const qrPayload = `DOCTORAPPOINTMENTS:HOSPITAL:${hospitalId}`;
  const { hash, salt } = await hashPassword(password);

  // D1 batch is transactional. The conditional invite update and all account inserts
  // either commit together or roll back together.
  const results = await db.batch([
    db.prepare('UPDATE clinic_registration_codes SET used_at = ?, used_by_hospital_id = ? WHERE id = ? AND used_at IS NULL AND expires_at > ?')
      .bind(now, hospitalId, invite.id, now),
    db.prepare(
      'INSERT INTO hospitals (id, name, branch_place, address, contact_number, booking_link, qr_payload, upi_id, upi_recipient_name, consultation_fee_paise, default_token_advance_paise, active_session_name, created_at, updated_at) ' +
      'SELECT ?, ?, ?, ?, ?, ?, ?, \'\', \'\', 0, 0, \'Not configured\', ?, ? WHERE EXISTS (SELECT 1 FROM clinic_registration_codes WHERE id = ? AND used_by_hospital_id = ?) AND (? = 0 OR NOT EXISTS (SELECT 1 FROM hospitals))'
    ).bind(hospitalId, clinicName, branchPlace, branchPlace, contactNumber, bookingLink, qrPayload, now, now, invite.id, hospitalId, env.SINGLE_HOSPITAL_MODE === 'true' ? 1 : 0),
    db.prepare('INSERT INTO hospital_branches (id, hospital_id, branch_name, place, address, contact_number, is_primary, created_at) SELECT ?, ?, ?, ?, ?, ?, 1, ? WHERE EXISTS (SELECT 1 FROM hospitals WHERE id = ?)')
      .bind(branchId, hospitalId, clinicName, branchPlace, branchPlace, contactNumber, now, hospitalId),
    db.prepare('INSERT INTO doctors (id, hospital_id, name, speciality, qualification, registration_number, published_contact_number, publish_contact_to_patients, avg_consult_minutes, active, created_at, updated_at) SELECT ?, ?, ?, \'Not configured\', \'\', \'\', \'\', 0, 12, 1, ?, ? WHERE EXISTS (SELECT 1 FROM hospitals WHERE id = ?)')
      .bind(doctorId, hospitalId, fullName, now, now, hospitalId),
    db.prepare('INSERT INTO doctor_locations (id, hospital_id, doctor_id, location_name, address, is_default) SELECT ?, ?, ?, ?, ?, 1 WHERE EXISTS (SELECT 1 FROM doctors WHERE id = ?)')
      .bind(locationId, hospitalId, doctorId, branchPlace, branchPlace, doctorId),
    db.prepare(
      'INSERT INTO staff_users (id, hospital_id, username, full_name, role_code, password_hash, password_salt, active, created_at, updated_at) ' +
      'SELECT ?, ?, ?, ?, \'ADMIN\', ?, ?, 1, ?, ? WHERE EXISTS (SELECT 1 FROM doctors WHERE id = ?)'
    ).bind(staffId, hospitalId, username, fullName, hash, salt, now, now, doctorId),
    db.prepare('INSERT INTO staff_permissions (staff_user_id, hospital_id, can_update_doctor_status, can_verify_upi, can_close_register, can_manage_staff, can_manage_drive) SELECT ?, ?, 1, 1, 1, 1, 1 WHERE EXISTS (SELECT 1 FROM staff_users WHERE id = ?)')
      .bind(staffId, hospitalId, staffId)
  ]);
  const created = await db.prepare('SELECT id FROM staff_users WHERE id = ? AND hospital_id = ?').bind(staffId, hospitalId).first();
  if (!created) return jsonResponse({ error: 'Registration could not be completed. The code may have just been used; please try a new invitation code.' }, 409, request, env);

  await writeAuditLog(db, {
    hospitalId, actorStaffId: staffId, actorName: fullName, actorRole: 'ADMIN',
    actionType: 'CLINIC_REGISTERED', entityType: 'hospitals', entityId: hospitalId,
    summary: `Clinic registered by initial administrator (${username})`
  });
  const session = await createSession(db, { staffId, hospitalId, roleCode: 'ADMIN' });
  return jsonResponse({
    token: session.rawToken, expiresAt: session.expiresAt,
    staff: { id: staffId, hospitalId, username, fullName, role: 'ADMIN' },
    clinic: { id: hospitalId, name: clinicName, branchPlace, contactNumber },
    setupRequired: true
  }, 201, request, env);
}

async function handleBootstrapAdmin(request, db, env) {
  const ip = getClientIp(request);
  if (!(await enforceRateLimit(db, `bootstrap:${ip}`, 10, 60_000))) {
    return jsonResponse({ error: 'Too many requests' }, 429, request, env);
  }

  const body = await parseJson(request);
  const hospitalId = String(body.hospitalId || '').trim();
  const username = String(body.username || '').trim().toLowerCase();
  const fullName = String(body.fullName || '').trim();
  const password = String(body.password || '');

  if (!hospitalId || username.length < 3 || fullName.length < 2 || password.length < 8) {
    return jsonResponse({
      error: 'Provide hospitalId, username (>=3 chars), fullName, and password (>=8 chars).'
    }, 400, request, env);
  }

  if (!env.BOOTSTRAP_SETUP_SECRET || String(env.BOOTSTRAP_SETUP_SECRET).length < 24) {
    return jsonResponse({ error: 'Administrator setup is disabled until a strong BOOTSTRAP_SETUP_SECRET (at least 24 characters) is configured.' }, 503, request, env);
  }
  const providedSecret = request.headers.get('X-Bootstrap-Secret') || '';
  if (providedSecret !== env.BOOTSTRAP_SETUP_SECRET) {
    return jsonResponse({ error: 'Invalid bootstrap setup secret' }, 403, request, env);
  }

  const hospital = await db.prepare('SELECT id FROM hospitals WHERE id = ?').bind(hospitalId).first();
  if (!hospital) {
    return jsonResponse({ error: 'Hospital not found' }, 404, request, env);
  }

  const existingCount = await db
    .prepare('SELECT COUNT(*) AS cnt FROM staff_users WHERE hospital_id = ?')
    .bind(hospitalId)
    .first();
  if (Number(existingCount?.cnt || 0) > 0) {
    return jsonResponse({ error: 'Hospital administrator already claimed. Use Staff Login.' }, 409, request, env);
  }

  const { hash, salt } = await hashPassword(password);
  const staffId = `staff_${randomHex(8)}`;
  const now = new Date().toISOString();

  await db
    .prepare(
      'INSERT INTO staff_users (id, hospital_id, username, full_name, role_code, password_hash, password_salt, active, created_at, updated_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?, ?)'
    )
    .bind(staffId, hospitalId, username, fullName, 'ADMIN', hash, salt, now, now)
    .run();

  await db
    .prepare(
      'INSERT INTO staff_permissions (staff_user_id, hospital_id, can_update_doctor_status, can_verify_upi, can_close_register, can_manage_staff, can_manage_drive) ' +
      'VALUES (?, ?, 1, 1, 1, 1, 1)'
    )
    .bind(staffId, hospitalId)
    .run();

  await writeAuditLog(db, {
    hospitalId,
    actorStaffId: staffId,
    actorName: fullName,
    actorRole: 'ADMIN',
    actionType: 'ADMIN_BOOTSTRAP',
    entityType: 'staff_users',
    entityId: staffId,
    summary: `Initial hospital administrator account claimed (${username})`
  });

  const session = await createSession(db, { staffId, hospitalId, roleCode: 'ADMIN' });
  return jsonResponse({
    token: session.rawToken,
    expiresAt: session.expiresAt,
    staff: { id: staffId, hospitalId, username, fullName, role: 'ADMIN' }
  }, 201, request, env);
}

async function handleLogin(request, db, env) {
  const ip = getClientIp(request);
  if (!(await enforceRateLimit(db, `login:${ip}`, 20, 60_000))) {
    return jsonResponse({ error: 'Too many login attempts. Try again shortly.' }, 429, request, env);
  }

  const body = await parseJson(request);
  const hospitalId = String(body.hospitalId || '').trim();
  const username = String(body.username || '').trim().toLowerCase();
  const password = String(body.password || '');

  if (!hospitalId || !username || !password) {
    return jsonResponse({ error: 'hospitalId, username, and password are required' }, 400, request, env);
  }

  const user = await db
    .prepare(
      'SELECT u.id, u.hospital_id, u.username, u.full_name, u.role_code, u.password_hash, u.password_salt, u.active, ' +
      'p.can_update_doctor_status, p.can_verify_upi, p.can_close_register, p.can_manage_staff, p.can_manage_drive ' +
      'FROM staff_users u LEFT JOIN staff_permissions p ON p.staff_user_id = u.id ' +
      'WHERE u.hospital_id = ? AND u.username = ?'
    )
    .bind(hospitalId, username)
    .first();

  if (!user || Number(user.active) !== 1) {
    return jsonResponse({ error: 'Invalid credentials' }, 401, request, env);
  }

  const valid = await verifyPassword(password, user.password_hash, user.password_salt);
  if (!valid) {
    return jsonResponse({ error: 'Invalid credentials' }, 401, request, env);
  }

  const session = await createSession(db, {
    staffId: user.id,
    hospitalId: user.hospital_id,
    roleCode: user.role_code
  });

  await writeAuditLog(db, {
    hospitalId: user.hospital_id,
    actorStaffId: user.id,
    actorName: user.full_name,
    actorRole: user.role_code,
    actionType: 'STAFF_LOGIN',
    entityType: 'staff_sessions',
    entityId: session.sessionId,
    summary: `Staff sign-in (${user.username})`
  });

  return jsonResponse({
    token: session.rawToken,
    expiresAt: session.expiresAt,
    staff: {
      id: user.id,
      hospitalId: user.hospital_id,
      username: user.username,
      fullName: user.full_name,
      role: user.role_code,
      permissions: {
        canUpdateDoctorStatus: Boolean(user.can_update_doctor_status),
        canVerifyUpi: Boolean(user.can_verify_upi),
        canCloseRegister: Boolean(user.can_close_register),
        canManageStaff: Boolean(user.can_manage_staff),
        canManageDrive: Boolean(user.can_manage_drive)
      }
    }
  }, 200, request, env);
}

async function handleLogout(request, db, env) {
  const token = extractBearerToken(request);
  if (token) {
    const tokenHash = await sha256Hex(token);
    await db
      .prepare('UPDATE staff_sessions SET revoked_at = ? WHERE token_hash = ?')
      .bind(new Date().toISOString(), tokenHash)
      .run();
  }
  return jsonResponse({ loggedOut: true }, 200, request, env);
}

async function createSession(db, { staffId, hospitalId, roleCode }) {
  const rawToken = randomToken(32);
  const tokenHash = await sha256Hex(rawToken);
  const sessionId = `sess_${randomHex(8)}`;
  const now = new Date().toISOString();
  // Remember staff sessions across app restarts; explicit Sign Out revokes the token.
  const expiresAt = new Date(Date.now() + 30 * 24 * 60 * 60 * 1000).toISOString();

  await db
    .prepare(
      'INSERT INTO staff_sessions (id, token_hash, hospital_id, staff_user_id, role_code, expires_at, created_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?)'
    )
    .bind(sessionId, tokenHash, hospitalId, staffId, roleCode, expiresAt, now)
    .run();

  return { sessionId, rawToken, expiresAt };
}

function extractBearerToken(request) {
  const auth = request.headers.get('Authorization') || '';
  if (!auth.startsWith('Bearer ')) return null;
  return auth.slice(7).trim();
}

async function requireStaffSession(request, db) {
  const rawToken = extractBearerToken(request);
  if (!rawToken) return null;
  const tokenHash = await sha256Hex(rawToken);
  const row = await db
    .prepare(
      'SELECT s.id AS session_id, s.hospital_id, s.staff_user_id, s.role_code, s.expires_at, s.revoked_at, ' +
      'u.full_name, u.username, u.active, ' +
      'p.can_update_doctor_status, p.can_verify_upi, p.can_close_register, p.can_manage_staff, p.can_manage_drive ' +
      'FROM staff_sessions s ' +
      'JOIN staff_users u ON u.id = s.staff_user_id ' +
      'LEFT JOIN staff_permissions p ON p.staff_user_id = u.id ' +
      'WHERE s.token_hash = ?'
    )
    .bind(tokenHash)
    .first();

  if (!row || row.revoked_at || Number(row.active) !== 1) return null;
  if (Date.now() > Date.parse(row.expires_at)) return null;
  return row;
}

async function handleListPublicHospitals(request, url, db, env) {
  const date = url.searchParams.get('date') || indiaOperatingDate();
  const hospitalsRes = await db
    .prepare(
      'SELECT h.id, h.name, h.branch_place, h.address, h.contact_number, h.booking_link, h.qr_payload, ' +
      'h.upi_id, h.upi_recipient_name, h.upi_qr_payload, h.consultation_fee_paise, h.default_token_advance_paise, h.minimum_booking_payment_paise, h.active_session_name ' +
      'FROM hospitals h'
    )
    .all();

  const doctorsRes = await db
    .prepare(
      'SELECT d.id, d.hospital_id, d.name, d.speciality, d.qualification, d.registration_number, ' +
      'd.published_contact_number, d.publish_contact_to_patients, d.avg_consult_minutes ' +
      'FROM doctors d WHERE d.active = 1'
    )
    .all();

  const sundayScheduleRes = await db.prepare(
    'SELECT DISTINCT doctor_id FROM doctor_schedules WHERE day_of_week = 0 AND active = 1'
  ).all();
  const sundayWorkingDoctors = new Set((sundayScheduleRes.results || []).map(row => row.doctor_id));

  const consultingRes = await db.prepare(
    "SELECT DISTINCT doctor_id FROM queue_entries WHERE operating_date = ? AND status = 'IN_CONSULTATION'"
  ).bind(date).all();
  const consultingDoctors = new Set((consultingRes.results || []).map(row => row.doctor_id));

  const availRes = await db
    .prepare(
      'SELECT * FROM doctor_availability WHERE operating_date <= ? AND end_date >= ? ORDER BY CASE WHEN operating_date = ? AND end_date = ? THEN 0 ELSE 1 END, updated_at DESC'
    )
    .bind(date, date, date, date)
    .all();
  const rangeStart = date;
  const rangeEndDate = new Date(date + 'T00:00:00Z');
  rangeEndDate.setUTCDate(rangeEndDate.getUTCDate() + 90);
  const rangeEnd = rangeEndDate.toISOString().slice(0, 10);
  const rangeRes = await db
    .prepare(
      'SELECT hospital_id, doctor_id, operating_date, end_date, location_status, chamber_status, schedule_visible, is_holiday_or_leave, blocked_reason, delay_minutes ' +
      'FROM doctor_availability WHERE operating_date <= ? AND end_date >= ? ORDER BY CASE WHEN operating_date = ? AND end_date = ? THEN 0 ELSE 1 END, updated_at DESC'
    )
    .bind(rangeEnd, rangeStart, date, date)
    .all();
  const availabilityRanges = (rangeRes.results || []).map(row => ({
    hospitalId: row.hospital_id,
    doctorId: row.doctor_id,
    operatingDate: row.operating_date,
    endDate: row.end_date,
    locationStatus: row.location_status || 'NOT_CONFIRMED',
    chamberStatus: row.chamber_status || 'NOT_CONFIRMED',
    scheduleVisible: Number(row.schedule_visible) === 1,
    isHolidayOrLeave: Number(row.is_holiday_or_leave) === 1,
    blockedReason: row.blocked_reason || '',
    delayMinutes: Number(row.delay_minutes || 0)
  }));

  const availByDoctor = new Map();
  for (const row of availRes.results || []) {
    if (!availByDoctor.has(row.doctor_id)) {
      availByDoctor.set(row.doctor_id, row);
    }
  }
  // For dates outside any published range, expose the latest earlier status.
  // This keeps the PWA's date-specific fallback aligned with booking validation.
  for (const doc of doctorsRes.results || []) {
    if (availByDoctor.has(doc.id)) continue;
    const previous = await db.prepare(
      'SELECT * FROM doctor_availability WHERE hospital_id = ? AND doctor_id = ? AND end_date < ? ORDER BY end_date DESC, updated_at DESC LIMIT 1'
    ).bind(doc.hospital_id, doc.id, date).first();
    if (previous) availByDoctor.set(doc.id, previous);
  }

  const doctors = (doctorsRes.results || []).map((doc) => {
    const avail = availByDoctor.get(doc.id);
    return {
      id: doc.id,
      hospitalId: doc.hospital_id,
      name: doc.name,
      speciality: doc.speciality,
      qualification: doc.qualification,
      registrationNumber: doc.registration_number,
      // Only expose doctor contact number if explicitly published
      publishedContactNumber: Number(doc.publish_contact_to_patients) === 1 ? doc.published_contact_number : '',
      publishContactToPatients: Number(doc.publish_contact_to_patients) === 1,
      sundayWorking: sundayWorkingDoctors.has(doc.id),
      currentlyConsulting: consultingDoctors.has(doc.id),
      avgConsultMinutes: Number(doc.avg_consult_minutes),
      locationStatus: avail?.location_status || 'NOT_CONFIRMED',
      chamberStatus: avail?.chamber_status || 'NOT_CONFIRMED',
      scheduleVisible: avail ? Number(avail.schedule_visible) === 1 : true,
      isHolidayOrLeave: avail ? Number(avail.is_holiday_or_leave) === 1 : false,
      breakActive: avail ? Number(avail.break_active) === 1 : false,
      breakMinutes: avail ? Number(avail.break_minutes) : 0,
      delayMinutes: avail ? Number(avail.delay_minutes) : 0
    };
  });

  const hospitals = (hospitalsRes.results || []).map((h) => ({
    id: h.id,
    name: h.name,
    branchPlace: h.branch_place,
    address: h.address,
    contactNumber: h.contact_number,
    bookingLink: h.booking_link,
    qrPayload: h.qr_payload,
    upiId: h.upi_id,
    upiRecipientName: h.upi_recipient_name,
    upiQrPayload: h.upi_qr_payload || "",
    consultationFeeRupees: Math.round(Number(h.consultation_fee_paise) / 100),
    defaultTokenAdvanceRupees: Math.round(Number(h.default_token_advance_paise) / 100),
    minimumBookingPaymentRupees: Math.round(Number(h.minimum_booking_payment_paise || 0) / 100),
    activeSessionName: h.active_session_name
  }));

  return jsonResponse({ date, hospitals, doctors, availabilityRanges, availabilityRangeEnd: rangeEnd }, 200, request, env);
}

async function handleCreateBooking(request, db, env, isStaffCall, session = null) {
  const ip = getClientIp(request);
  if (!isStaffCall && !(await enforceRateLimit(db, `book:${ip}`, 30, 60_000))) {
    return jsonResponse({ error: 'Too many booking attempts. Please wait a moment.' }, 429, request, env);
  }

  const body = await parseJson(request);
  const hospitalId = String(body.hospitalId || '').trim();
  const doctorId = String(body.doctorId || '').trim();
  const operatingDate = String(body.operatingDate || '').trim();
  // Patient time-slot selection is permanently disabled; hospital assigns session & queue timing.
  const staffIssuedTiming = isStaffCall && body.issuedTimingLabel
    ? String(body.issuedTimingLabel).trim().slice(0, 80)
    : '';
  const patientName = String(body.patientName || '').trim();
  const mobileNumber = String(body.mobileNumber || '').replace(/\D/g, '');
  const phoneOwner = body.phoneOwner === 'FAMILY_MEMBER' ? 'FAMILY_MEMBER' : 'PATIENT_OWN';
  const villagePlace = String(body.villagePlace || '').trim();
  const bookingType = isStaffCall
    ? (body.bookingType === 'WALK_IN' ? 'WALK_IN' : 'RECEPTION_BOOKING')
    : 'ONLINE_PATIENT';
  const idempotencyKey = body.idempotencyKey ? String(body.idempotencyKey).trim() : null;
  const payTokenNowViaUpi = Boolean(body.payTokenNowViaUpi) || (!isStaffCall && Number(body.bookingPaymentRupees || 0) > 0);
  const requestedBookingPaymentPaise = Math.round(Number(body.bookingPaymentRupees || 0) * 100);
  const notes = String(body.notes || '').trim();

  if (isStaffCall && session && hospitalId !== session.hospital_id) {
    return jsonResponse({ error: 'Cross-hospital booking denied' }, 403, request, env);
  }

  if (!hospitalId || !doctorId || !/^\d{4}-\d{2}-\d{2}$/.test(operatingDate)) {
    return jsonResponse({ error: 'Valid hospitalId, doctorId, and operatingDate (YYYY-MM-DD) required' }, 400, request, env);
  }
  if (patientName.length < 2 || mobileNumber.length !== 10 || villagePlace.length < 2) {
    return jsonResponse({ error: 'Invalid patient details: name, 10-digit mobile, and village are required' }, 400, request, env);
  }

  // Idempotent replay protection
  if (idempotencyKey) {
    const existing = await fetchJoinedBookingByWhere(db, 'a.hospital_id = ? AND a.idempotency_key = ?', [hospitalId, idempotencyKey]);
    if (existing) {
      return jsonResponse({ duplicate: true, booking: formatBookingResponse(existing) }, 200, request, env);
    }
  }

  const hospital = await db.prepare('SELECT * FROM hospitals WHERE id = ?').bind(hospitalId).first();
  const doctor = await db.prepare('SELECT * FROM doctors WHERE id = ? AND hospital_id = ?').bind(doctorId, hospitalId).first();
  if (!hospital || !doctor) {
    return jsonResponse({ error: 'Hospital or doctor not found' }, 404, request, env);
  }

  if (!isStaffCall) {
    const duplicatePatientBooking = await fetchJoinedBookingByWhere(
      db,
      "a.hospital_id = ? AND a.operating_date = ? AND a.patient_id IN (SELECT id FROM patients WHERE hospital_id = ? AND LOWER(TRIM(full_name)) = LOWER(TRIM(?)) AND mobile_number = ?)",
      [hospitalId, operatingDate, hospitalId, patientName, mobileNumber]
    );
    if (duplicatePatientBooking) {
      return jsonResponse({ error: 'DUPLICATE_PATIENT_BOOKING', message: 'A booking already exists for this patient and mobile number on the selected date.', booking: formatBookingResponse(duplicatePatientBooking) }, 409, request, env);
    }
  }

  if (!isStaffCall) {
    const minimumPaymentPaise = Math.max(0, Number(hospital.minimum_booking_payment_paise || 0));
    if (requestedBookingPaymentPaise < minimumPaymentPaise) {
      return jsonResponse({
        error: 'MINIMUM_BOOKING_PAYMENT',
        minimumBookingPaymentRupees: Math.ceil(minimumPaymentPaise / 100),
        message: `Minimum booking payment is ₹${Math.ceil(minimumPaymentPaise / 100)}. Please enter that amount or more.`
      }, 400, request, env);
    }
    if (requestedBookingPaymentPaise <= 0) {
      return jsonResponse({ error: 'BOOKING_PAYMENT_REQUIRED', message: 'Enter your booking payment amount to continue.' }, 400, request, env);
    }
  }

  const receptionistSessionOverride = isStaffCall && (operatingDayOfWeek(operatingDate) !== 0 || Boolean(body.staffOverride));
  let selectedSession = await selectDoctorSession(
    db, hospitalId, doctorId, operatingDate,
    hospital.active_session_name || 'Clinic session',
    Number(doctor.avg_consult_minutes || 12),
    env
  );
  // Reception staff can register real arrivals on weekdays even when configured
  // sessions have ended or reached capacity. Sunday still requires an explicit
  // staff override; public/online booking rules remain unchanged.
  if (!selectedSession && receptionistSessionOverride) {
    selectedSession = {
      id: `staff-override-${operatingDate}`,
      session_name: staffIssuedTiming || 'Reception override',
      start_minutes: 540,
      end_minutes: 780
    };
  }
  if (!selectedSession) {
    const sundayHoliday = operatingDayOfWeek(operatingDate) === 0;
    if (!isStaffCall && !sundayHoliday) {
      const todayIndia = indiaOperatingDate(env);
      const latestDate = new Date(todayIndia + 'T00:00:00Z');
      latestDate.setUTCDate(latestDate.getUTCDate() + 4);
      const latestAllowedDate = latestDate.toISOString().slice(0, 10);
      if (operatingDate < todayIndia || operatingDate > latestAllowedDate) {
        return jsonResponse({ error: 'BOOKING_WINDOW_LIMIT', message: 'Please select one of the next five dates.' }, 409, request, env);
      }
    }
    return jsonResponse({
      error: sundayHoliday ? 'CLINIC_SUNDAY_HOLIDAY' : 'NO_SESSIONS_AVAILABLE',
      message: sundayHoliday
        ? 'The clinic is closed on Sundays unless the receptionist marks this date as a working day.'
        : 'The clinic has no configured consultation session remaining for this date.'
    }, 409, request, env);
  }
  if (!isStaffCall) {
    const todayIndia = indiaOperatingDate(env);
    const latestDate = new Date(todayIndia + 'T00:00:00Z');
    latestDate.setUTCDate(latestDate.getUTCDate() + 4);
    const latestAllowedDate = latestDate.toISOString().slice(0, 10);
    if (operatingDate < todayIndia || operatingDate > latestAllowedDate) {
      return jsonResponse({ error: 'BOOKING_WINDOW_LIMIT', message: 'Please select one of the next five dates.' }, 409, request, env);
    }
  }
  const sessionId = String(selectedSession.id);
  const sessionName = String(selectedSession.session_name);
  const sessionStartMinutes = Number(selectedSession.start_minutes);
  const sessionEndMinutes = Number(selectedSession.end_minutes);
  const arrivalWindow = legacyArrivalWindowForSession(sessionStartMinutes);
  const issuedTimingLabel = staffIssuedTiming || sessionName;

  const settings = await db.prepare('SELECT * FROM hospital_settings WHERE hospital_id = ?').bind(hospitalId).first();
  let avail = await db
    .prepare(
      'SELECT * FROM doctor_availability WHERE hospital_id = ? AND doctor_id = ? AND operating_date <= ? AND end_date >= ? ORDER BY CASE WHEN operating_date = ? AND end_date = ? THEN 0 ELSE 1 END, updated_at DESC LIMIT 1'
    )
    .bind(hospitalId, doctorId, operatingDate, operatingDate, operatingDate, operatingDate)
    .first();

  // When no date range covers the requested day, inherit the most recent
  // earlier confirmed status. Future leave ranges never affect earlier dates.
  if (!avail) {
    avail = await db.prepare(
      'SELECT * FROM doctor_availability WHERE hospital_id = ? AND doctor_id = ? AND end_date < ? ORDER BY end_date DESC, updated_at DESC LIMIT 1'
    ).bind(hospitalId, doctorId, operatingDate).first();
  }

  const staffOverride = receptionistSessionOverride;
  const availabilityCheck = checkAvailabilityForBooking(avail, settings, staffOverride);
  if (!availabilityCheck.allowed) {
    const hospitalClosed = String(avail?.blocked_reason || '').toLowerCase().includes('clinic closed by receptionist');
    return jsonResponse({
      error: hospitalClosed ? 'HOSPITAL_CLOSED' : availabilityCheck.reason,
      message: hospitalClosed ? 'The clinic is closed on this date. Please choose another date.' : availabilityCheck.reason,
      blocked: true
    }, 409, request, env);
  }

  const now = new Date().toISOString();
  const patientId = `pat_${randomHex(8)}`;
  const appointmentId = `apt_${randomHex(8)}`;
  const queueEntryId = `que_${randomHex(8)}`;
  const paymentId = `pay_${randomHex(8)}`;

  // Both online bookings and receptionist walk-ins receive the next number in one shared series.
  // Online payment remains pending for verification at the clinic.
  let assignedQueueNum = 0;
  let bookingRef = '';
  const qrToken = `DAQ-${randomHex(6).toUpperCase()}`;

  for (let attempt = 0; attempt < 3; attempt++) {
    const sequenceRow = await db.prepare(
      'INSERT INTO queue_sequences (hospital_id, doctor_id, operating_date, last_queue_number) VALUES (?, ?, ?, 1) ' +
      'ON CONFLICT(hospital_id, doctor_id, operating_date) DO UPDATE SET last_queue_number = last_queue_number + 1 ' +
      'RETURNING last_queue_number'
    ).bind(hospitalId, doctorId, operatingDate).first();
    assignedQueueNum = Number(sequenceRow?.last_queue_number || 0);
    if (assignedQueueNum < 1) throw new Error('Could not allocate the next shared queue number.');
    bookingRef = formatBookingReference(hospitalId, assignedQueueNum, operatingDate);

    try {
      await db
        .prepare(
          'INSERT INTO patients (id, hospital_id, full_name, mobile_number, phone_owner, village_place, created_at) ' +
          'VALUES (?, ?, ?, ?, ?, ?, ?)'
        )
        .bind(patientId, hospitalId, patientName, mobileNumber, phoneOwner, villagePlace, now)
        .run();

      try {
        await db.prepare(
          'INSERT INTO appointments (id, hospital_id, doctor_id, patient_id, booking_ref, qr_verification_token, idempotency_key, operating_date, arrival_window, session_id, session_name, session_start_minutes, session_end_minutes, booking_type, notes, created_by_staff_id, created_at) ' +
          'VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
        ).bind(
          appointmentId, hospitalId, doctorId, patientId, bookingRef, qrToken, idempotencyKey,
          operatingDate, arrivalWindow, sessionId, sessionName, sessionStartMinutes, sessionEndMinutes,
          bookingType, notes, session?.staff_user_id || null, now
        ).run();
      } catch (insertError) {
        if (!String(insertError?.message || '').includes('session_id')) throw insertError;
        await db.prepare(
          'INSERT INTO appointments (id, hospital_id, doctor_id, patient_id, booking_ref, qr_verification_token, idempotency_key, operating_date, arrival_window, booking_type, notes, created_by_staff_id, created_at) ' +
          'VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
        ).bind(
          appointmentId, hospitalId, doctorId, patientId, bookingRef, qrToken, idempotencyKey,
          operatingDate, arrivalWindow, bookingType, notes, session?.staff_user_id || null, now
        ).run();
      }

      const initialEta = sessionStartMinutes;
      try {
        await db
          .prepare(
            'INSERT INTO queue_entries (id, appointment_id, hospital_id, doctor_id, operating_date, queue_number, status, is_emergency_priority, estimated_consult_minutes, issued_timing_label, alert_status, updated_at) ' +
            'VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?)'
          )
          .bind(queueEntryId, appointmentId, hospitalId, doctorId, operatingDate, assignedQueueNum, 'WAITING', initialEta, issuedTimingLabel, 'NONE', now)
          .run();
      } catch (qInsertErr) {
        if (!String(qInsertErr?.message || '').includes('issued_timing_label')) throw qInsertErr;
        await db
          .prepare(
            'INSERT INTO queue_entries (id, appointment_id, hospital_id, doctor_id, operating_date, queue_number, status, is_emergency_priority, estimated_consult_minutes, updated_at) ' +
            'VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, ?)'
          )
          .bind(queueEntryId, appointmentId, hospitalId, doctorId, operatingDate, assignedQueueNum, 'WAITING', initialEta, now)
          .run();
      }

      break;
    } catch (err) {
      if (attempt === 2) throw err;
      if (!isStaffCall) assignedQueueNum = -Number.parseInt(randomHex(6), 16) - 1;
    }
  }

  const feePaise = Number(hospital.consultation_fee_paise);
  const advancePaise = payTokenNowViaUpi ? (isStaffCall ? Number(hospital.default_token_advance_paise) : requestedBookingPaymentPaise) : 0;
  const balanceDuePaise = Math.max(0, feePaise - advancePaise);
  const paymentMode = payTokenNowViaUpi ? 'UPI' : 'UNPAID';
  const verificationState = 'PENDING';

  await db
    .prepare(
      'INSERT INTO payment_records (id, appointment_id, hospital_id, fee_paise, advance_paise, collected_paise, balance_due_paise, payment_mode, transaction_ref, verification_state, updated_at) ' +
      'VALUES (?, ?, ?, ?, ?, 0, ?, ?, ?, ?, ?)'
    )
    .bind(paymentId, appointmentId, hospitalId, feePaise, advancePaise, balanceDuePaise, paymentMode, '', verificationState, now)
    .run();

  await recalculateAndPersistQueue(db, { hospitalId, doctorId, operatingDate });

  const created = await fetchJoinedBookingByWhere(db, 'a.id = ?', [appointmentId]);

  return jsonResponse({ booking: formatBookingResponse(created) }, 201, request, env);
}

async function handleClaimPublicQueueNumber(request, db, env) {
  const ip = getClientIp(request);
  if (!(await enforceRateLimit(db, `public-queue-claim:${ip}`, 12, 60_000))) {
    return jsonResponse({ error: 'Too many attempts. Please wait and try again.' }, 429, request, env);
  }
  const body = await parseJson(request);
  const hospitalId = String(body.hospitalId || '').trim();
  const bookingRef = String(body.bookingRef || '').trim();
  const qrToken = String(body.qrVerificationToken || '').trim();
  if (!hospitalId || !bookingRef || !/^DAQ-[A-F0-9]{6,64}$/i.test(qrToken)) {
    return jsonResponse({ error: 'A valid booking reference and appointment QR token are required.' }, 400, request, env);
  }

  const appt = await db.prepare(
    'SELECT a.id, a.booking_ref, a.qr_verification_token, a.booking_type, a.created_at, a.doctor_id, a.operating_date, ' +
    'q.id AS queue_id, q.queue_number, q.status, p.verification_state ' +
    'FROM appointments a JOIN queue_entries q ON q.appointment_id = a.id ' +
    'JOIN payment_records p ON p.appointment_id = a.id ' +
    'WHERE a.hospital_id = ? AND UPPER(a.booking_ref) = UPPER(?)'
  ).bind(hospitalId, bookingRef).first();
  if (!appt || !constantTimeSecretEqual(String(appt.qr_verification_token || ''), qrToken)) {
    return jsonResponse({ error: 'Booking could not be verified. Check the appointment QR and reference.' }, 404, request, env);
  }
  if (appt.booking_type !== 'ONLINE_PATIENT') {
    return jsonResponse({ error: 'This action is only available for online patient bookings.' }, 409, request, env);
  }

  if (Number(appt.queue_number) > 0) {
    return jsonResponse({
      ok: true,
      alreadyIssued: true,
      bookingRef: appt.booking_ref,
      queueNumber: Number(appt.queue_number),
      paymentVerificationState: appt.verification_state,
      message: 'Your queue number is already issued. Clinic payment verification is still separate.'
    }, 200, request, env);
  }

  let queueNumber = 0;
  for (let attempt = 0; attempt < 4; attempt += 1) {
    const latest = await db.prepare(
      'SELECT queue_number FROM queue_entries WHERE id = ? AND hospital_id = ?'
    ).bind(appt.queue_id, hospitalId).first();
    if (!latest) return jsonResponse({ error: 'Booking queue entry was not found.' }, 404, request, env);
    if (Number(latest.queue_number) > 0) {
      queueNumber = Number(latest.queue_number);
      break;
    }

    const sequenceRow = await db.prepare(
      'INSERT INTO queue_sequences (hospital_id, doctor_id, operating_date, last_queue_number) VALUES (?, ?, ?, 1) ' +
      'ON CONFLICT(hospital_id, doctor_id, operating_date) DO UPDATE SET last_queue_number = last_queue_number + 1 ' +
      'RETURNING last_queue_number'
    ).bind(hospitalId, appt.doctor_id, appt.operating_date).first();
    const nextNumber = Number(sequenceRow?.last_queue_number || 0);
    try {
      const updated = await db.prepare(
        "UPDATE queue_entries SET queue_number = ?, status = 'WAITING', updated_at = ? WHERE id = ? AND hospital_id = ? AND queue_number < 1"
      ).bind(nextNumber, new Date().toISOString(), appt.queue_id, hospitalId).run();
      if (Number(updated?.meta?.changes || 0) === 1) {
        queueNumber = nextNumber;
        break;
      }
    } catch (err) {
      if (attempt === 3 && !String(err?.message || '').toLowerCase().includes('unique')) throw err;
    }
  }

  if (!queueNumber) {
    const latest = await db.prepare(
      'SELECT queue_number FROM queue_entries WHERE id = ? AND hospital_id = ?'
    ).bind(appt.queue_id, hospitalId).first();
    queueNumber = Number(latest?.queue_number || 0);
  }
  if (queueNumber < 1) {
    return jsonResponse({ error: 'QUEUE_NUMBER_ALLOCATION_FAILED', message: 'Please retry once or contact the receptionist.' }, 409, request, env);
  }

  await recalculateAndPersistQueue(db, {
    hospitalId,
    doctorId: appt.doctor_id,
    operatingDate: appt.operating_date
  });
  return jsonResponse({
    ok: true,
    alreadyIssued: false,
    bookingRef: appt.booking_ref,
    queueNumber,
    paymentVerificationState: appt.verification_state,
    message: 'Queue number issued. The receptionist will verify the actual UPI payment at the clinic.'
  }, 200, request, env);
}


async function handlePublicLiveStatus(request, url, db, env) {
  const ip = getClientIp(request);
  if (!(await enforceRateLimit(db, `public-live-status:${ip}`, 30, 60_000))) {
    return jsonResponse({ error: 'Too many live status requests. Please wait and try again.' }, 429, request, env);
  }
  const hospitalId = String(url.searchParams.get('hospitalId') || '').trim();
  const operatingDate = String(url.searchParams.get('date') || indiaOperatingDate()).trim();
  if (!hospitalId || !/^\\d{4}-\\d{2}-\\d{2}$/.test(operatingDate)) {
    return jsonResponse({ error: 'A hospital and valid appointment date are required.' }, 400, request, env);
  }
  const current = await db.prepare(
    'SELECT queue_number, consult_started_at FROM queue_entries ' +
    'WHERE hospital_id = ? AND operating_date = ? AND status = ? ' +
    'ORDER BY consult_started_at DESC LIMIT 1'
  ).bind(hospitalId, operatingDate, 'IN_CONSULTATION').first();
  return jsonResponse({
    consultationStarted: Boolean(current),
    nowServingQueue: current ? Number(current.queue_number) : null
  }, 200, request, env);
}

async function handlePublicQueueLookup(request, url, db, env) {
  const ip = getClientIp(request);
  if (!(await enforceRateLimit(db, `public-queue-lookup:${ip}`, 20, 60_000))) {
    return jsonResponse({ error: 'Too many queue lookup requests. Please wait and try again.' }, 429, request, env);
  }
  const hospitalId = String(url.searchParams.get('hospitalId') || '').trim();
  const query = String(url.searchParams.get('query') || '').trim();
  const patientName = String(url.searchParams.get('patientName') || '').trim();
  const mobileNumber = String(url.searchParams.get('mobileNumber') || '').replace(/\D/g, '');
  const operatingDate = url.searchParams.get('date') || indiaOperatingDate();
  const hasReference = query.length >= 3;
  const hasPatientIdentity = patientName.length >= 2 && mobileNumber.length === 10;
  if (!hospitalId || (!hasReference && !hasPatientIdentity) || (Boolean(patientName) !== Boolean(mobileNumber))) {
    return jsonResponse({ error: 'Enter a booking reference or both the patient name and registered 10-digit mobile number.' }, 400, request, env);
  }

  let nowServing = null;
  try {
    nowServing = await db
      .prepare(
        'SELECT queue_number, consult_started_at FROM queue_entries WHERE hospital_id = ? AND operating_date = ? AND status = ? LIMIT 1'
      )
      .bind(hospitalId, operatingDate, 'IN_CONSULTATION')
      .first();
  } catch (err) {
    if (!String(err?.message || '').includes('consult_started_at')) throw err;
    nowServing = await db
      .prepare(
        'SELECT queue_number FROM queue_entries WHERE hospital_id = ? AND operating_date = ? AND status = ? LIMIT 1'
      )
      .bind(hospitalId, operatingDate, 'IN_CONSULTATION')
      .first();
  }

  const digits = query.replace(/\D/g, '');
  let rows;
  try {
    rows = await db
      .prepare(
        'SELECT a.*, ' +
        'pat.full_name, pat.village_place, ' +
        'q.queue_number, q.status, q.estimated_consult_minutes, q.is_emergency_priority, ' +
        'q.issued_timing_label, q.consult_started_at, q.consult_ended_at, q.actual_duration_seconds, ' +
        'q.alert_status, q.alert_turn_key, q.last_alerted_at, q.alert_acknowledged_at, pay.verification_state AS payment_verification_state ' +
        'FROM appointments a ' +
        'JOIN patients pat ON pat.id = a.patient_id ' +
        'JOIN queue_entries q ON q.appointment_id = a.id ' +
        'LEFT JOIN payment_records pay ON pay.appointment_id = a.id ' +
        'WHERE a.hospital_id = ? AND a.operating_date = ? AND ((? <> \'\' AND UPPER(a.booking_ref) = UPPER(?)) OR (? <> \'\' AND LOWER(TRIM(pat.full_name)) = LOWER(TRIM(?)) AND pat.mobile_number = ?)) ' +
        'ORDER BY q.queue_number ASC'
      )
      .bind(hospitalId, operatingDate, query, query, patientName, patientName, mobileNumber)
      .all();
  } catch (err) {
    if (!String(err?.message || '').includes('issued_timing_label')) throw err;
    rows = await db
      .prepare(
        'SELECT a.*, ' +
        'pat.full_name, pat.village_place, ' +
        'q.queue_number, q.status, q.estimated_consult_minutes, q.is_emergency_priority, pay.verification_state AS payment_verification_state ' +
        'FROM appointments a ' +
        'JOIN patients pat ON pat.id = a.patient_id ' +
        'JOIN queue_entries q ON q.appointment_id = a.id ' +
        'LEFT JOIN payment_records pay ON pay.appointment_id = a.id ' +
        'WHERE a.hospital_id = ? AND a.operating_date = ? AND ((? <> \'\' AND UPPER(a.booking_ref) = UPPER(?)) OR (? <> \'\' AND LOWER(TRIM(pat.full_name)) = LOWER(TRIM(?)) AND pat.mobile_number = ?)) ' +
        'ORDER BY q.queue_number ASC'
      )
      .bind(hospitalId, operatingDate, query, query, patientName, patientName, mobileNumber)
      .all();
  }

  return jsonResponse({
    nowServingQueue: nowServing ? Number(nowServing.queue_number) : null,
    nowServingStartedAt: nowServing?.consult_started_at || null,
    kannadaVoiceMessage: KANNADA_QUEUE_ALERT_MESSAGE,
    results: (rows.results || []).map((r) => {
      const alertStatus = r.alert_status || 'NONE';
      const activeAlert = r.status === 'WAITING' && (alertStatus === 'SENT' || alertStatus === 'QUEUED_RETRY');
      return {
        appointmentId: r.id,
        bookingRef: r.booking_ref,
        patientName: r.full_name,
        villagePlace: r.village_place,
        operatingDate: r.operating_date,
        arrivalWindow: r.arrival_window,
        sessionName: r.session_name || '',
        issuedTimingLabel: r.issued_timing_label || r.session_name || '',
        queueNumber: Number(r.queue_number),
        status: r.status,
        paymentVerificationState: r.payment_verification_state || 'PENDING',
        estimatedConsultMinutes: Number(r.estimated_consult_minutes),
        isEmergencyPriority: Number(r.is_emergency_priority) === 1,
        isPriorityReturn: Number(r.is_priority_return) === 1,
        consultStartedAt: r.consult_started_at || null,
        consultEndedAt: r.consult_ended_at || null,
        actualDurationSeconds: Number(r.actual_duration_seconds || 0),
        alertStatus,
        alertTurnKey: r.alert_turn_key || '',
        lastAlertedAt: r.last_alerted_at || null,
        alertAcknowledgedAt: r.alert_acknowledged_at || null,
        activeAlert,
        kannadaVoiceMessage: KANNADA_QUEUE_ALERT_MESSAGE
      };
    })
  }, 200, request, env);
}

async function handlePublicAckAlert(request, db, env) {
  const body = await parseJson(request);
  const hospitalId = String(body.hospitalId || '').trim();
  const bookingRef = String(body.bookingRef || '').trim();
  const appointmentId = String(body.appointmentId || '').trim();
  const turnKey = String(body.turnKey || '').trim();
  if (!hospitalId || (!bookingRef && !appointmentId)) {
    return jsonResponse({ error: 'hospitalId and bookingRef or appointmentId required' }, 400, request, env);
  }

  const appt = appointmentId
    ? await db.prepare('SELECT id FROM appointments WHERE id = ? AND hospital_id = ?').bind(appointmentId, hospitalId).first()
    : await db.prepare('SELECT id FROM appointments WHERE UPPER(booking_ref) = UPPER(?) AND hospital_id = ?').bind(bookingRef, hospitalId).first();

  if (!appt) {
    return jsonResponse({ error: 'Appointment not found' }, 404, request, env);
  }

  const now = new Date().toISOString();
  try {
    await db
      .prepare(
        'UPDATE queue_entries SET alert_status = ?, alert_acknowledged_at = ?, updated_at = ? ' +
        'WHERE appointment_id = ? AND hospital_id = ?' +
        (turnKey ? ' AND (alert_turn_key = ? OR alert_turn_key = \'\')' : '')
      )
      .bind(...(turnKey ? ['DELIVERED', now, now, appt.id, hospitalId, turnKey] : ['DELIVERED', now, now, appt.id, hospitalId]))
      .run();

    await db
      .prepare(
        'UPDATE queue_alerts SET status = ?, updated_at = ? ' +
        'WHERE appointment_id = ? AND hospital_id = ?' +
        (turnKey ? ' AND turn_key = ?' : '')
      )
      .bind(...(turnKey ? ['DELIVERED', now, appt.id, hospitalId, turnKey] : ['DELIVERED', now, appt.id, hospitalId]))
      .run();
  } catch (err) {
    if (!String(err?.message || '').includes('queue_alerts') && !String(err?.message || '').includes('alert_acknowledged_at')) {
      throw err;
    }
  }

  return jsonResponse({ ok: true, appointmentId: appt.id, alertStatus: 'DELIVERED', acknowledgedAt: now }, 200, request, env);
}

async function handlePublicQrVerify(request, url, db, env) {
  const token = String(url.searchParams.get('token') || '').trim();
  if (!token) {
    return jsonResponse({ error: 'QR token required' }, 400, request, env);
  }
  const row = await db
    .prepare(
      'SELECT a.*, q.queue_number, q.status ' +
      'FROM appointments a JOIN queue_entries q ON q.appointment_id = a.id ' +
      'WHERE a.qr_verification_token = ? OR UPPER(a.booking_ref) = UPPER(?)'
    )
    .bind(token, token)
    .first();

  if (!row) {
    return jsonResponse({ valid: false }, 404, request, env);
  }
  // Safe public verification payload — NO full mobile number or medical info exposed
  return jsonResponse({
    valid: true,
    bookingRef: row.booking_ref,
    hospitalId: row.hospital_id,
    operatingDate: row.operating_date,
    arrivalWindow: row.arrival_window,
    sessionName: row.session_name || '',
    queueNumber: Number(row.queue_number),
    status: row.status
  }, 200, request, env);
}

async function handleStaffQrVerify(request, url, db, env, session) {
  const token = String(url.searchParams.get('token') || '').trim();
  if (!token) return jsonResponse({ error: 'QR token required' }, 400, request, env);
  const row = await db.prepare(
    'SELECT a.id, a.hospital_id, a.doctor_id, a.booking_ref, a.qr_verification_token, a.operating_date, a.arrival_window, a.session_name, a.booking_type, ' +
    'pat.full_name, pat.mobile_number, pat.phone_owner, pat.village_place, d.name AS doctor_name, ' +
    'q.queue_number, q.status, p.fee_paise, p.advance_paise, p.collected_paise, p.balance_due_paise, p.payment_mode, p.transaction_ref, p.verification_state ' +
    'FROM appointments a JOIN patients pat ON pat.id = a.patient_id JOIN doctors d ON d.id = a.doctor_id ' +
    'JOIN queue_entries q ON q.appointment_id = a.id JOIN payment_records p ON p.appointment_id = a.id ' +
    'WHERE a.hospital_id = ? AND (a.qr_verification_token = ? OR UPPER(a.booking_ref) = UPPER(?)) LIMIT 1'
  ).bind(session.hospital_id, token, token).first();
  if (!row) return jsonResponse({ valid: false, error: 'Appointment not found in your hospital' }, 404, request, env);
  return jsonResponse({
    valid: true,
    appointmentId: row.id,
    bookingRef: row.booking_ref,
    operatingDate: row.operating_date,
    arrivalWindow: row.arrival_window,
    sessionName: row.session_name || '',
    bookingType: row.booking_type,
    patientName: row.full_name,
    doctorName: row.doctor_name,
    mobileNumber: row.mobile_number,
    phoneOwner: row.phone_owner,
    villagePlace: row.village_place,
    queueNumber: Number(row.queue_number),
    status: row.status,
    feeRupees: Math.round(Number(row.fee_paise || 0) / 100),
    advancePaidRupees: Math.round(Number(row.advance_paise || 0) / 100),
    collectedRupees: Math.round(Number(row.collected_paise || 0) / 100),
    balanceDueRupees: Math.round(Number(row.balance_due_paise || 0) / 100),
    paymentMode: row.payment_mode,
    verificationState: row.verification_state
  }, 200, request, env);
}

async function handleStaffQrCheckIn(request, db, env, session) {
  const body = await parseJson(request);
  const token = String(body.token || '').trim();
  if (!token) return jsonResponse({ error: 'QR token required' }, 400, request, env);

  const row = await db.prepare(
    'SELECT a.id, a.hospital_id, a.booking_ref, a.operating_date, q.queue_number, q.status, p.verification_state ' +
    'FROM appointments a JOIN queue_entries q ON q.appointment_id = a.id ' +
    'JOIN payment_records p ON p.appointment_id = a.id ' +
    'WHERE a.hospital_id = ? AND (a.qr_verification_token = ? OR UPPER(a.booking_ref) = UPPER(?)) LIMIT 1'
  ).bind(session.hospital_id, token, token).first();
  if (!row) return jsonResponse({ error: 'Appointment not found in your hospital' }, 404, request, env);

  // Only staff-verified UPI or collected cash payments can be checked in.
  if (row.verification_state !== 'VERIFIED' && row.verification_state !== 'COLLECTED') {
    return jsonResponse({
      error: 'PAYMENT_NOT_VERIFIED',
      message: 'Verify the payment in the clinic account before confirming arrival.',
      verificationState: row.verification_state
    }, 409, request, env);
  }

  const existing = await db.prepare(
    'SELECT appointment_id, arrived_at, arrived_by_staff_id FROM patient_arrival_checkins WHERE appointment_id = ? AND hospital_id = ?'
  ).bind(row.id, session.hospital_id).first();
  if (existing) {
    return jsonResponse({
      ok: true,
      alreadyCheckedIn: true,
      appointmentId: row.id,
      bookingRef: row.booking_ref,
      queueNumber: Number(row.queue_number),
      queueStatus: row.status,
      arrivedAt: existing.arrived_at
    }, 200, request, env);
  }

  const now = new Date().toISOString();
  const inserted = await db.prepare(
    'INSERT OR IGNORE INTO patient_arrival_checkins (appointment_id, hospital_id, arrived_at, arrived_by_staff_id) VALUES (?, ?, ?, ?)'
  ).bind(row.id, session.hospital_id, now, session.staff_user_id).run();

  const saved = await db.prepare(
    'SELECT appointment_id, arrived_at, arrived_by_staff_id FROM patient_arrival_checkins WHERE appointment_id = ? AND hospital_id = ?'
  ).bind(row.id, session.hospital_id).first();

  // The primary key makes simultaneous scans idempotent; only the winning insert is audited as a new arrival.
  const newlyInserted = Number(inserted?.meta?.changes || 0) > 0;
  if (newlyInserted) {
    await writeAuditLog(db, {
      hospitalId: session.hospital_id,
      actorStaffId: session.staff_user_id,
      actorName: session.full_name,
      actorRole: session.role_code,
      actionType: 'PATIENT_ARRIVAL_CONFIRMED',
      entityType: 'patient_arrival_checkins',
      entityId: row.id,
      summary: `Arrival confirmed for ${row.booking_ref} (Q-${row.queue_number})`
    });
  }

  return jsonResponse({
    ok: true,
    alreadyCheckedIn: !newlyInserted,
    appointmentId: row.id,
    bookingRef: row.booking_ref,
    queueNumber: Number(row.queue_number),
    queueStatus: row.status,
    arrivedAt: saved?.arrived_at || now
  }, 200, request, env);
}

async function handleStaffDashboard(request, url, db, env, session) {
  const requestedHosp = url.searchParams.get('hospitalId');
  if (requestedHosp && requestedHosp !== session.hospital_id) {
    return jsonResponse({ error: 'Cross-hospital access forbidden' }, 403, request, env);
  }
  const operatingDate = url.searchParams.get('date') || indiaOperatingDate();
  const hospitalId = session.hospital_id;

  const hospital = await db.prepare('SELECT * FROM hospitals WHERE id = ?').bind(hospitalId).first();
  const doctors = await db.prepare('SELECT * FROM doctors WHERE hospital_id = ?').bind(hospitalId).all();
  let appointments;
  try {
    appointments = await db
      .prepare(
        'SELECT a.id, a.hospital_id, a.doctor_id, a.booking_ref, a.qr_verification_token, a.operating_date, a.arrival_window, a.session_name, a.session_start_minutes, a.session_end_minutes, a.booking_type, a.notes, a.created_at, ' +
        'pat.full_name, pat.mobile_number, pat.phone_owner, pat.village_place, ' +
        'q.queue_number, q.status, q.is_emergency_priority, q.estimated_consult_minutes, ' +
        'q.issued_timing_label, q.consult_started_at, q.consult_ended_at, q.actual_duration_seconds, ' +
        'q.alert_status, q.alert_turn_key, q.last_alerted_at, q.alert_acknowledged_at, ' +
        'p.fee_paise, p.advance_paise, p.collected_paise, p.balance_due_paise, p.payment_mode, p.transaction_ref, p.verification_state ' +
        'FROM appointments a ' +
        'JOIN patients pat ON pat.id = a.patient_id ' +
        'JOIN queue_entries q ON q.appointment_id = a.id ' +
        'JOIN payment_records p ON p.appointment_id = a.id ' +
        'WHERE a.hospital_id = ? AND a.operating_date = ? ' +
        'ORDER BY q.queue_number ASC'
      )
      .bind(hospitalId, operatingDate)
      .all();
  } catch (err) {
    if (!String(err?.message || '').includes('issued_timing_label') && !String(err?.message || '').includes('session_name')) throw err;
    appointments = await db
      .prepare(
        'SELECT a.id, a.hospital_id, a.doctor_id, a.booking_ref, a.qr_verification_token, a.operating_date, a.arrival_window, a.booking_type, a.notes, a.created_at, ' +
        'pat.full_name, pat.mobile_number, pat.phone_owner, pat.village_place, ' +
        'q.queue_number, q.status, q.is_emergency_priority, q.estimated_consult_minutes, ' +
        'p.fee_paise, p.advance_paise, p.collected_paise, p.balance_due_paise, p.payment_mode, p.transaction_ref, p.verification_state ' +
        'FROM appointments a ' +
        'JOIN patients pat ON pat.id = a.patient_id ' +
        'JOIN queue_entries q ON q.appointment_id = a.id ' +
        'JOIN payment_records p ON p.appointment_id = a.id ' +
        'WHERE a.hospital_id = ? AND a.operating_date = ? ' +
        'ORDER BY q.queue_number ASC'
      )
      .bind(hospitalId, operatingDate)
      .all();
  }

  const availability = await db
    .prepare('SELECT * FROM doctor_availability WHERE hospital_id = ? ORDER BY operating_date ASC')
    .bind(hospitalId)
    .all();

  const staff = await db
    .prepare(
      'SELECT u.id, u.username, u.full_name, u.role_code, u.active, ' +
      'p.can_update_doctor_status, p.can_verify_upi, p.can_close_register, p.can_manage_staff, p.can_manage_drive ' +
      'FROM staff_users u LEFT JOIN staff_permissions p ON p.staff_user_id = u.id ' +
      'WHERE u.hospital_id = ?'
    )
    .bind(hospitalId)
    .all();

  const auditLogs = await db
    .prepare('SELECT * FROM audit_logs WHERE hospital_id = ? ORDER BY created_at DESC LIMIT 30')
    .bind(hospitalId)
    .all();

  const driveConn = await db
    .prepare('SELECT google_email, folder_path_template, status, connected_at FROM hospital_drive_connections WHERE hospital_id = ?')
    .bind(hospitalId)
    .first();

  const registers = await db
    .prepare('SELECT * FROM daily_registers WHERE hospital_id = ? ORDER BY created_at DESC LIMIT 20')
    .bind(hospitalId)
    .all();

  let recentAlerts = [];
  try {
    const alertRes = await db
      .prepare('SELECT * FROM queue_alerts WHERE hospital_id = ? AND operating_date = ? ORDER BY updated_at DESC LIMIT 30')
      .bind(hospitalId, operatingDate)
      .all();
    recentAlerts = alertRes.results || [];
  } catch (err) {
    if (!String(err?.message || '').includes('queue_alerts')) throw err;
  }

  return jsonResponse({
    hospital,
    doctors: doctors.results || [],
    appointments: appointments.results || [],
    availability: availability.results || [],
    staff: staff.results || [],
    auditLogs: auditLogs.results || [],
    driveConnection: driveConn || null,
    savedRegisters: registers.results || [],
    recentAlerts,
    kannadaVoiceMessage: KANNADA_QUEUE_ALERT_MESSAGE
  }, 200, request, env);
}

async function handleQueueStatusAction(request, db, env, session, appointmentId) {
  const body = await parseJson(request);
  const action = String(body.action || '').trim();

  let appt;
  try {
    appt = await db
      .prepare(
        'SELECT a.id, a.hospital_id, a.doctor_id, a.operating_date, q.queue_number, q.status, q.is_emergency_priority, q.consult_started_at ' +
        'FROM appointments a JOIN queue_entries q ON q.appointment_id = a.id ' +
        'WHERE a.id = ? AND a.hospital_id = ?'
      )
      .bind(appointmentId, session.hospital_id)
      .first();
  } catch (err) {
    if (!String(err?.message || '').includes('consult_started_at')) throw err;
    appt = await db
      .prepare(
        'SELECT a.id, a.hospital_id, a.doctor_id, a.operating_date, q.queue_number, q.status, q.is_emergency_priority ' +
        'FROM appointments a JOIN queue_entries q ON q.appointment_id = a.id ' +
        'WHERE a.id = ? AND a.hospital_id = ?'
      )
      .bind(appointmentId, session.hospital_id)
      .first();
  }

  if (!appt) {
    return jsonResponse({ error: 'Appointment not found in your hospital' }, 404, request, env);
  }

  const now = new Date().toISOString();
  let alertedPatients = [];
  let consultStartedAt = appt.consult_started_at || null;
  let consultEndedAt = null;
  let actualDurationSeconds = 0;

  if (action === 'START_CONSULTATION') {
    if (session.role_code !== 'DOCTOR' && session.role_code !== 'ADMIN' && Number(session.can_update_doctor_status) !== 1) {
      return jsonResponse({ error: 'Only doctor, admin, or authorised staff can start consultation' }, 403, request, env);
    }

    const activeConsult = await db
      .prepare(
        'SELECT appointment_id, queue_number FROM queue_entries ' +
        'WHERE hospital_id = ? AND doctor_id = ? AND operating_date = ? AND status = ? AND appointment_id != ? LIMIT 1'
      )
      .bind(session.hospital_id, appt.doctor_id, appt.operating_date, 'IN_CONSULTATION', appointmentId)
      .first();
    if (activeConsult) {
      return jsonResponse({
        error: 'ACTIVE_CONSULTATION_EXISTS',
        message: 'Complete active consultation before starting another.',
        activeAppointmentId: activeConsult.appointment_id,
        activeQueueNumber: Number(activeConsult.queue_number)
      }, 409, request, env);
    }

    if (appt.status !== 'WAITING' && appt.status !== 'IN_CONSULTATION') {
      return jsonResponse({
        error: 'INVALID_QUEUE_TRANSITION',
        message: 'Only a waiting patient can start consultation.'
      }, 409, request, env);
    }

    consultStartedAt = appt.status === 'IN_CONSULTATION' && appt.consult_started_at ? appt.consult_started_at : now;

    if (appt.status !== 'IN_CONSULTATION') {
      try {
        await db
          .prepare(
            'UPDATE queue_entries SET status = ?, consult_started_at = ?, consult_ended_at = NULL, actual_duration_seconds = 0, ' +
            "alert_status = CASE WHEN alert_status = 'SENT' THEN 'DELIVERED' ELSE alert_status END, updated_at = ? " +
            'WHERE appointment_id = ? AND hospital_id = ?'
          )
          .bind('IN_CONSULTATION', consultStartedAt, now, appointmentId, session.hospital_id)
          .run();
      } catch (err) {
        if (!String(err?.message || '').includes('consult_started_at')) throw err;
        await db
          .prepare('UPDATE queue_entries SET status = ?, updated_at = ? WHERE appointment_id = ? AND hospital_id = ?')
          .bind('IN_CONSULTATION', now, appointmentId, session.hospital_id)
          .run();
      }

      await writeAuditLog(db, {
        hospitalId: session.hospital_id,
        actorStaffId: session.staff_user_id,
        actorName: session.full_name,
        actorRole: session.role_code,
        actionType: 'CONSULTATION_STARTED',
        entityType: 'queue_entries',
        entityId: appointmentId,
        summary: `Started consultation for Q-${appt.queue_number} at ${consultStartedAt}`
      });
    }

    await recalculateAndPersistQueue(db, {
      hospitalId: session.hospital_id,
      doctorId: appt.doctor_id,
      operatingDate: appt.operating_date
    });

    alertedPatients = await dispatchNextThreeAlerts(db, {
      hospitalId: session.hospital_id,
      doctorId: appt.doctor_id,
      operatingDate: appt.operating_date,
      turnKey: `turn:${appointmentId}:${consultStartedAt}`,
      now
    });
  } else if (action === 'COMPLETE_CONSULTATION') {
    if (session.role_code !== 'DOCTOR' && session.role_code !== 'ADMIN' && Number(session.can_update_doctor_status) !== 1) {
      return jsonResponse({ error: 'Only doctor, admin, or authorised staff can complete consultation' }, 403, request, env);
    }

    consultStartedAt = appt.consult_started_at || now;
    consultEndedAt = now;
    const startMs = Date.parse(consultStartedAt);
    const endMs = Date.parse(consultEndedAt);
    actualDurationSeconds = Number.isFinite(startMs) && Number.isFinite(endMs)
      ? Math.max(0, Math.round((endMs - startMs) / 1000))
      : 0;

    try {
      await db
        .prepare(
          'UPDATE queue_entries SET status = ?, consult_started_at = ?, consult_ended_at = ?, actual_duration_seconds = ?, updated_at = ? ' +
          'WHERE appointment_id = ? AND hospital_id = ?'
        )
        .bind('COMPLETED', consultStartedAt, consultEndedAt, actualDurationSeconds, now, appointmentId, session.hospital_id)
        .run();
    } catch (err) {
      if (!String(err?.message || '').includes('consult_ended_at')) throw err;
      await db
        .prepare('UPDATE queue_entries SET status = ?, updated_at = ? WHERE appointment_id = ? AND hospital_id = ?')
        .bind('COMPLETED', now, appointmentId, session.hospital_id)
        .run();
    }

    await writeAuditLog(db, {
      hospitalId: session.hospital_id,
      actorStaffId: session.staff_user_id,
      actorName: session.full_name,
      actorRole: session.role_code,
      actionType: 'CONSULTATION_COMPLETED',
      entityType: 'queue_entries',
      entityId: appointmentId,
      summary: `Completed consultation for Q-${appt.queue_number} (duration ${actualDurationSeconds}s)`
    });

    await recalculateAndPersistQueue(db, {
      hospitalId: session.hospital_id,
      doctorId: appt.doctor_id,
      operatingDate: appt.operating_date
    });
  } else if (action === 'MARK_ABSENT' || action === 'CANCEL') {
    const nextStatus = action === 'MARK_ABSENT' ? 'ABSENT' : 'CANCELLED';
    try {
      await db
        .prepare("UPDATE queue_entries SET status = ?, alert_status = 'NONE', updated_at = ? WHERE appointment_id = ? AND hospital_id = ?")
        .bind(nextStatus, now, appointmentId, session.hospital_id)
        .run();
    } catch (err) {
      if (!String(err?.message || '').includes('alert_status')) throw err;
      await db
        .prepare('UPDATE queue_entries SET status = ?, updated_at = ? WHERE appointment_id = ? AND hospital_id = ?')
        .bind(nextStatus, now, appointmentId, session.hospital_id)
        .run();
    }

    await recalculateAndPersistQueue(db, {
      hospitalId: session.hospital_id,
      doctorId: appt.doctor_id,
      operatingDate: appt.operating_date
    });

    alertedPatients = await reevaluateActiveTurnAlerts(db, {
      hospitalId: session.hospital_id,
      doctorId: appt.doctor_id,
      operatingDate: appt.operating_date,
      now
    });
  } else if (action === 'MARK_RETURNED_PRIORITY') {
    if (appt.status !== 'ABSENT') {
      return jsonResponse({ error: 'Only a patient marked absent can be returned to the priority queue.' }, 409, request, env);
    }
    await db.prepare(
      "UPDATE queue_entries SET status = 'WAITING', is_priority_return = 1, alert_status = 'NONE', alert_turn_key = '', updated_at = ? WHERE appointment_id = ? AND hospital_id = ?"
    ).bind(now, appointmentId, session.hospital_id).run();
    await writeAuditLog(db, {
      hospitalId: session.hospital_id,
      actorStaffId: session.staff_user_id,
      actorName: session.full_name,
      actorRole: session.role_code,
      actionType: 'PATIENT_RETURNED_PRIORITY',
      entityType: 'queue_entries',
      entityId: appointmentId,
      summary: `Returned Q-${appt.queue_number} from absent status with priority return`
    });
    await recalculateAndPersistQueue(db, {
      hospitalId: session.hospital_id,
      doctorId: appt.doctor_id,
      operatingDate: appt.operating_date
    });
    alertedPatients = await reevaluateActiveTurnAlerts(db, {
      hospitalId: session.hospital_id,
      doctorId: appt.doctor_id,
      operatingDate: appt.operating_date,
      now
    });
  } else if (action === 'TOGGLE_EMERGENCY') {
    if (session.role_code !== 'DOCTOR' && session.role_code !== 'ADMIN') {
      return jsonResponse({ error: 'Only doctor or admin can apply clinical emergency priority' }, 403, request, env);
    }
    const nextPriority = Number(appt.is_emergency_priority) === 1 ? 0 : 1;
    await db
      .prepare('UPDATE queue_entries SET is_emergency_priority = ?, updated_at = ? WHERE appointment_id = ? AND hospital_id = ?')
      .bind(nextPriority, now, appointmentId, session.hospital_id)
      .run();
    await writeAuditLog(db, {
      hospitalId: session.hospital_id,
      actorStaffId: session.staff_user_id,
      actorName: session.full_name,
      actorRole: session.role_code,
      actionType: 'EMERGENCY_PRIORITY_CHANGED',
      entityType: 'queue_entries',
      entityId: appointmentId,
      summary: `Emergency priority set to ${nextPriority === 1 ? 'ON' : 'OFF'}`
    });

    await recalculateAndPersistQueue(db, {
      hospitalId: session.hospital_id,
      doctorId: appt.doctor_id,
      operatingDate: appt.operating_date
    });

    alertedPatients = await reevaluateActiveTurnAlerts(db, {
      hospitalId: session.hospital_id,
      doctorId: appt.doctor_id,
      operatingDate: appt.operating_date,
      now
    });
  } else {
    return jsonResponse({ error: 'Unsupported queue action' }, 400, request, env);
  }

  return jsonResponse({
    ok: true,
    appointmentId,
    action,
    consultStartedAt,
    consultEndedAt,
    actualDurationSeconds,
    alertedPatients,
    kannadaVoiceMessage: KANNADA_QUEUE_ALERT_MESSAGE
  }, 200, request, env);
}

async function handleUpdateQueueTiming(request, db, env, session, appointmentId) {
  const body = await parseJson(request);
  const issuedTimingLabel = body.issuedTimingLabel !== undefined
    ? String(body.issuedTimingLabel || '').trim().slice(0, 80)
    : undefined;
  const sessionName = body.sessionName !== undefined
    ? String(body.sessionName || '').trim().slice(0, 80)
    : undefined;
  const requestedQueueNum = body.queueNumber !== undefined && body.queueNumber !== null
    ? Number(body.queueNumber)
    : null;

  if (requestedQueueNum !== null && (!Number.isInteger(requestedQueueNum) || requestedQueueNum < 1)) {
    return jsonResponse({ error: 'Queue number must be a positive integer' }, 400, request, env);
  }

  const appt = await db
    .prepare(
      'SELECT a.id, a.hospital_id, a.doctor_id, a.operating_date, a.session_name, q.id AS queue_id, q.queue_number ' +
      'FROM appointments a JOIN queue_entries q ON q.appointment_id = a.id ' +
      'WHERE a.id = ? AND a.hospital_id = ?'
    )
    .bind(appointmentId, session.hospital_id)
    .first();
  if (!appt) {
    return jsonResponse({ error: 'Appointment not found in your hospital' }, 404, request, env);
  }

  const now = new Date().toISOString();
  let finalQueueNumber = Number(appt.queue_number);

  if (requestedQueueNum !== null && requestedQueueNum !== finalQueueNumber) {
    const conflicting = await db
      .prepare(
        'SELECT id, appointment_id FROM queue_entries ' +
        'WHERE hospital_id = ? AND doctor_id = ? AND operating_date = ? AND queue_number = ?'
      )
      .bind(session.hospital_id, appt.doctor_id, appt.operating_date, requestedQueueNum)
      .first();

    if (conflicting) {
      const tempNum = -Math.floor(Date.now() % 100000000) - 1;
      await db
        .prepare('UPDATE queue_entries SET queue_number = ?, updated_at = ? WHERE id = ? AND hospital_id = ?')
        .bind(tempNum, now, conflicting.id, session.hospital_id)
        .run();
      await db
        .prepare('UPDATE queue_entries SET queue_number = ?, updated_at = ? WHERE id = ? AND hospital_id = ?')
        .bind(requestedQueueNum, now, appt.queue_id, session.hospital_id)
        .run();
      await db
        .prepare('UPDATE queue_entries SET queue_number = ?, updated_at = ? WHERE id = ? AND hospital_id = ?')
        .bind(finalQueueNumber, now, conflicting.id, session.hospital_id)
        .run();
    } else {
      await db
        .prepare('UPDATE queue_entries SET queue_number = ?, updated_at = ? WHERE id = ? AND hospital_id = ?')
        .bind(requestedQueueNum, now, appt.queue_id, session.hospital_id)
        .run();
    }
    finalQueueNumber = requestedQueueNum;
  }

  if (sessionName) {
    try {
      await db
        .prepare('UPDATE appointments SET session_name = ? WHERE id = ? AND hospital_id = ?')
        .bind(sessionName, appointmentId, session.hospital_id)
        .run();
    } catch (err) {
      if (!String(err?.message || '').includes('session_name')) throw err;
    }
  }

  if (issuedTimingLabel !== undefined) {
    try {
      await db
        .prepare('UPDATE queue_entries SET issued_timing_label = ?, updated_at = ? WHERE appointment_id = ? AND hospital_id = ?')
        .bind(issuedTimingLabel, now, appointmentId, session.hospital_id)
        .run();
    } catch (err) {
      if (!String(err?.message || '').includes('issued_timing_label')) throw err;
    }
  }

  await recalculateAndPersistQueue(db, {
    hospitalId: session.hospital_id,
    doctorId: appt.doctor_id,
    operatingDate: appt.operating_date
  });

  await reevaluateActiveTurnAlerts(db, {
    hospitalId: session.hospital_id,
    doctorId: appt.doctor_id,
    operatingDate: appt.operating_date,
    now
  });

  await writeAuditLog(db, {
    hospitalId: session.hospital_id,
    actorStaffId: session.staff_user_id,
    actorName: session.full_name,
    actorRole: session.role_code,
    actionType: 'QUEUE_TIMING_UPDATED',
    entityType: 'queue_entries',
    entityId: appointmentId,
    summary: `Issued Q-${finalQueueNumber}${issuedTimingLabel ? ` (${issuedTimingLabel})` : ''}`
  });

  const updated = await fetchJoinedBookingByWhere(db, 'a.id = ?', [appointmentId]);
  return jsonResponse({ ok: true, booking: formatBookingResponse(updated) }, 200, request, env);
}

async function handleUpdateDoctorStatus(request, db, env, session) {
  if (session.role_code !== 'DOCTOR' && session.role_code !== 'ADMIN' && Number(session.can_update_doctor_status) !== 1) {
    return jsonResponse({ error: 'Not authorised to update doctor status' }, 403, request, env);
  }

  const body = await parseJson(request);
  const doctorId = String(body.doctorId || '').trim();
  const operatingDate = String(body.operatingDate || indiaOperatingDate()).trim();
  const doctor = await db.prepare('SELECT id FROM doctors WHERE id = ? AND hospital_id = ?').bind(doctorId, session.hospital_id).first();
  if (!doctor) {
    return jsonResponse({ error: 'Doctor not found in your hospital' }, 404, request, env);
  }

  const existing = await db
    .prepare('SELECT * FROM doctor_availability WHERE hospital_id = ? AND doctor_id = ? AND operating_date = ? AND end_date = ?')
    .bind(session.hospital_id, doctorId, operatingDate, operatingDate)
    .first();

  const locationStatus = body.locationStatus || existing?.location_status || 'NOT_CONFIRMED';
  const chamberStatus = body.chamberStatus || existing?.chamber_status || 'NOT_CONFIRMED';
  const breakActive = body.breakActive !== undefined ? (body.breakActive ? 1 : 0) : Number(existing?.break_active || 0);
  const breakMinutes = body.breakMinutes !== undefined ? Number(body.breakMinutes) : Number(existing?.break_minutes || 0);
  const delayMinutes = body.delayMinutes !== undefined ? Number(body.delayMinutes) : Number(existing?.delay_minutes || 0);
  const scheduleVisible = body.scheduleVisible !== undefined ? (body.scheduleVisible ? 1 : 0) : (existing ? Number(existing.schedule_visible) : 1);
  const now = new Date().toISOString();

  await db
    .prepare(
      'INSERT INTO doctor_availability (id, hospital_id, doctor_id, operating_date, end_date, location_status, chamber_status, schedule_visible, is_holiday_or_leave, break_active, break_minutes, delay_minutes, blocked_reason, updated_by_staff_id, updated_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?, ?, ?) ' +
      'ON CONFLICT(hospital_id, doctor_id, operating_date, end_date) DO UPDATE SET ' +
      'location_status = excluded.location_status, chamber_status = excluded.chamber_status, schedule_visible = excluded.schedule_visible, ' +
      'break_active = excluded.break_active, break_minutes = excluded.break_minutes, delay_minutes = excluded.delay_minutes, ' +
      'updated_by_staff_id = excluded.updated_by_staff_id, updated_at = excluded.updated_at'
    )
    .bind(
      existing?.id || `avail_${randomHex(8)}`,
      session.hospital_id,
      doctorId,
      operatingDate,
      operatingDate,
      locationStatus,
      chamberStatus,
      scheduleVisible,
      breakActive,
      breakMinutes,
      delayMinutes,
      String(body.blockedReason || ''),
      session.staff_user_id,
      now
    )
    .run();

  await recalculateAndPersistQueue(db, { hospitalId: session.hospital_id, doctorId, operatingDate });

  await writeAuditLog(db, {
    hospitalId: session.hospital_id,
    actorStaffId: session.staff_user_id,
    actorName: session.full_name,
    actorRole: session.role_code,
    actionType: 'DOCTOR_STATUS_UPDATED',
    entityType: 'doctor_availability',
    entityId: doctorId,
    summary: `Status (${operatingDate}): location=${locationStatus}, chamber=${chamberStatus}, visible=${scheduleVisible === 1}`
  });

  return jsonResponse({ ok: true, operatingDate, locationStatus, chamberStatus, scheduleVisible: scheduleVisible === 1 }, 200, request, env);
}

async function handleSetDoctorAvailability(request, db, env, session) {
  if (session.role_code !== 'DOCTOR' && session.role_code !== 'ADMIN' && Number(session.can_update_doctor_status) !== 1) {
    return jsonResponse({ error: 'Not authorised to manage schedule visibility' }, 403, request, env);
  }
  const body = await parseJson(request);
  const doctorId = String(body.doctorId || '').trim();
  const startDate = String(body.startDate || '').trim();
  const endDate = String(body.endDate || startDate).trim();
  const scheduleVisible = body.scheduleVisible !== false ? 1 : 0;
  const isHolidayOrLeave = Boolean(body.isHolidayOrLeave) ? 1 : 0;
  const locationStatus = String(body.locationStatus || 'NOT_CONFIRMED');
  const blockedReason = String(body.blockedReason || '').trim();
  if (blockedReason === 'Doctor available from this date') {
    await db.prepare(
      "DELETE FROM doctor_availability WHERE hospital_id = ? AND doctor_id = ? AND blocked_reason = 'Doctor available from this date'"
    ).bind(session.hospital_id, doctorId).run();
  }
  const todayIso = indiaOperatingDate();
  const latestAvailability = await db.prepare(
    'SELECT chamber_status FROM doctor_availability ' +
    'WHERE hospital_id = ? AND doctor_id = ? AND operating_date <= ? AND end_date <= ? ' +
    'ORDER BY operating_date DESC, updated_at DESC LIMIT 1'
  ).bind(session.hospital_id, doctorId, todayIso, todayIso).first();
  const chamberStatus = String(body.chamberStatus || (
    scheduleVisible === 1 && isHolidayOrLeave === 0 && locationStatus === 'IN_TOWN' &&
    blockedReason === 'Doctor available from this date'
      ? 'IN_CHAMBER_ACTIVE'
      : scheduleVisible === 1 && isHolidayOrLeave === 0
        ? latestAvailability?.chamber_status || 'NOT_CONFIRMED'
        : 'NOT_CONFIRMED'
  ));

  if (!doctorId || !/^\d{4}-\d{2}-\d{2}$/.test(startDate) || !/^\d{4}-\d{2}-\d{2}$/.test(endDate)) {
    return jsonResponse({ error: 'Valid doctorId, startDate, and endDate required' }, 400, request, env);
  }
  const doctor = await db.prepare('SELECT id FROM doctors WHERE id = ? AND hospital_id = ?').bind(doctorId, session.hospital_id).first();
  if (!doctor) {
    return jsonResponse({ error: 'Doctor not found in your hospital' }, 404, request, env);
  }

  const now = new Date().toISOString();
  await db
    .prepare(
      'INSERT INTO doctor_availability (id, hospital_id, doctor_id, operating_date, end_date, location_status, chamber_status, schedule_visible, is_holiday_or_leave, break_active, break_minutes, delay_minutes, blocked_reason, updated_by_staff_id, updated_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 0, ?, ?, ?) ' +
      'ON CONFLICT(hospital_id, doctor_id, operating_date, end_date) DO UPDATE SET ' +
      'location_status = excluded.location_status, chamber_status = excluded.chamber_status, schedule_visible = excluded.schedule_visible, ' +
      'is_holiday_or_leave = excluded.is_holiday_or_leave, blocked_reason = excluded.blocked_reason, ' +
      'updated_by_staff_id = excluded.updated_by_staff_id, updated_at = excluded.updated_at'
    )
    .bind(
      `avail_${randomHex(8)}`,
      session.hospital_id,
      doctorId,
      startDate,
      endDate,
      locationStatus,
      chamberStatus,
      scheduleVisible,
      isHolidayOrLeave,
      blockedReason,
      session.staff_user_id,
      now
    )
    .run();

  await writeAuditLog(db, {
    hospitalId: session.hospital_id,
    actorStaffId: session.staff_user_id,
    actorName: session.full_name,
    actorRole: session.role_code,
    actionType: 'SCHEDULE_VISIBILITY_UPDATED',
    entityType: 'doctor_availability',
    entityId: doctorId,
    summary: `Schedule ${startDate}..${endDate}: visible=${scheduleVisible === 1}, leave=${isHolidayOrLeave === 1}`
  });

  return jsonResponse({ ok: true, startDate, endDate, scheduleVisible: scheduleVisible === 1 }, 200, request, env);
}

async function handleUpdatePayment(request, db, env, session, appointmentId) {
  const body = await parseJson(request);
  const record = await db
    .prepare('SELECT * FROM payment_records WHERE appointment_id = ? AND hospital_id = ?')
    .bind(appointmentId, session.hospital_id)
    .first();
  if (!record) {
    return jsonResponse({ error: 'Payment record not found in your hospital' }, 404, request, env);
  }

  const action = String(body.action || '').trim();
  const transactionRef = String(body.transactionRef || record.transaction_ref || '').trim();
  const note = String(body.note || '').trim();
  const now = new Date().toISOString();

  let newMode = record.payment_mode;
  let newState = record.verification_state;
  let collectedPaise = Number(record.collected_paise);
  let advancePaise = Number(record.advance_paise);
  let balanceDuePaise = Number(record.balance_due_paise);

  if (action === 'COLLECT_CASH') {
    newMode = 'CASH';
    newState = 'COLLECTED';
    collectedPaise = Number(record.fee_paise);
    balanceDuePaise = 0;
  } else if (action === 'SUBMIT_UPI_REF') {
    // Recording a typed reference or patient screenshot MUST keep payment PENDING until staff verifies account
    newMode = 'UPI';
    newState = 'PENDING';
  } else if (action === 'VERIFY_UPI') {
    if (session.role_code !== 'ADMIN' && Number(session.can_verify_upi) !== 1) {
      return jsonResponse({ error: 'Staff member not authorised to verify UPI payments' }, 403, request, env);
    }
    newMode = 'UPI';
    newState = 'VERIFIED';
    collectedPaise = Number(record.fee_paise);
    balanceDuePaise = 0;
  } else if (action === 'MARK_BALANCE_DUE') {
    newState = 'BALANCE_DUE';
    balanceDuePaise = Math.max(0, Number(record.fee_paise) - collectedPaise);
  } else if (action === 'REFUND') {
    newState = 'REFUNDED';
    advancePaise = 0;
    collectedPaise = 0;
    balanceDuePaise = 0;
  } else {
    return jsonResponse({ error: 'Unsupported payment action' }, 400, request, env);
  }

  await db
    .prepare(
      'UPDATE payment_records SET payment_mode = ?, verification_state = ?, advance_paise = ?, collected_paise = ?, balance_due_paise = ?, transaction_ref = ?, updated_at = ? ' +
      'WHERE id = ? AND hospital_id = ?'
    )
    .bind(newMode, newState, advancePaise, collectedPaise, balanceDuePaise, transactionRef, now, record.id, session.hospital_id)
    .run();

  await db
    .prepare(
      'INSERT INTO payment_verifications (id, payment_record_id, hospital_id, verified_by_staff_id, verified_by_name, previous_state, new_state, transaction_ref, verification_note, verified_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
    )
    .bind(
      `pver_${randomHex(8)}`,
      record.id,
      session.hospital_id,
      session.staff_user_id,
      session.full_name,
      record.verification_state,
      newState,
      transactionRef,
      note,
      now
    )
    .run();

  // Only a confirmed full payment releases the held booking into the shared queue.
  // Queue numbers are allocated here, on the server, for both online and walk-in bookings.
  if (['COLLECTED', 'VERIFIED'].includes(newState)) {
    const appt = await db.prepare(
      'SELECT a.id, a.doctor_id, a.operating_date, q.id AS queue_id, q.queue_number ' +
      'FROM appointments a JOIN queue_entries q ON q.appointment_id = a.id ' +
      'WHERE a.id = ? AND a.hospital_id = ?'
    ).bind(appointmentId, session.hospital_id).first();
    if (appt && Number(appt.queue_number) < 1) {
      let issued = false;
      for (let attempt = 0; attempt < 3 && !issued; attempt++) {
        const maxRow = await db.prepare(
          'SELECT COALESCE(MAX(queue_number), 0) AS max_q FROM queue_entries WHERE hospital_id = ? AND doctor_id = ? AND operating_date = ? AND queue_number > 0'
        ).bind(session.hospital_id, appt.doctor_id, appt.operating_date).first();
        const nextNumber = Number(maxRow?.max_q || 0) + 1;
        try {
          const allocation = await db.prepare(
            "UPDATE queue_entries SET queue_number = ?, status = 'WAITING', updated_at = ? WHERE id = ? AND hospital_id = ? AND queue_number < 1"
          ).bind(nextNumber, now, appt.queue_id, session.hospital_id).run();
          if (Number(allocation?.meta?.changes || 0) === 1) {
            issued = true;
          } else {
            // Another simultaneous confirmation may have won the compare-and-set.
            // Read its committed number rather than treating a zero-row update as success.
            const existingQueue = await db.prepare(
              'SELECT queue_number FROM queue_entries WHERE id = ? AND hospital_id = ?'
            ).bind(appt.queue_id, session.hospital_id).first();
            issued = Number(existingQueue?.queue_number || 0) > 0;
          }
        } catch (err) {
          if (String(err?.message || '').toLowerCase().includes('unique')) {
            if (attempt === 2) throw err;
            continue;
          }
          throw err;
        }
      }
      if (!issued) return jsonResponse({ error: 'QUEUE_NUMBER_ALLOCATION_FAILED', message: 'Payment was recorded, but the queue number could not be issued. Please retry from the clinic.' }, 409, request, env);
      await recalculateAndPersistQueue(db, { hospitalId: session.hospital_id, doctorId: appt.doctor_id, operatingDate: appt.operating_date });
    }
  }

  await writeAuditLog(db, {
    hospitalId: session.hospital_id,
    actorStaffId: session.staff_user_id,
    actorName: session.full_name,
    actorRole: session.role_code,
    actionType: `PAYMENT_${action}`,
    entityType: 'payment_records',
    entityId: record.id,
    summary: `Payment ${record.verification_state} -> ${newState} (${newMode}) ref=${transactionRef || 'none'}`
  });

  return jsonResponse({
    ok: true,
    payment: {
      appointmentId,
      paymentMode: newMode,
      verificationState: newState,
      collectedPaise,
      balanceDuePaise,
      transactionRef,
      verifiedBy: session.full_name,
      verifiedAt: now
    }
  }, 200, request, env);
}

async function handleCloseDailyRegister(request, db, env, session, fetchImpl) {
  if (session.role_code !== 'ADMIN' && Number(session.can_close_register) !== 1) {
    return jsonResponse({ error: 'Not authorised to close daily register' }, 403, request, env);
  }

  const body = await parseJson(request);
  const doctorId = String(body.doctorId || '').trim();
  const operatingDate = String(body.operatingDate || '').trim();
  const idempotencyKey = String(body.idempotencyKey || `${session.hospital_id}:${doctorId}:${operatingDate}`).trim();
  const closingTimeDisplay = String(body.closingTimeDisplay || new Date().toISOString().slice(11, 16)).trim();
  const localPdfFilename = String(body.localPdfFilename || `${operatingDate}_Daily_Register.pdf`).trim();
  const pdfBase64 = body.pdfBase64 ? String(body.pdfBase64) : null;
  const confirmStartFresh = body.confirmStartFresh !== false;

  if (!doctorId || !/^\d{4}-\d{2}-\d{2}$/.test(operatingDate)) {
    return jsonResponse({ error: 'doctorId and operatingDate required' }, 400, request, env);
  }

  // Idempotent return if already closed
  const existingClosure = await db
    .prepare('SELECT c.*, r.* FROM daily_closures c JOIN daily_registers r ON r.id = c.register_id WHERE c.hospital_id = ? AND c.doctor_id = ? AND c.operating_date = ?')
    .bind(session.hospital_id, doctorId, operatingDate)
    .first();
  if (existingClosure) {
    return jsonResponse({ alreadyClosed: true, closure: existingClosure }, 200, request, env);
  }

  const hospital = await db.prepare('SELECT * FROM hospitals WHERE id = ?').bind(session.hospital_id).first();
  const queueRows = await db
    .prepare(
      'SELECT q.status, p.fee_paise, p.advance_paise, p.collected_paise, p.balance_due_paise, p.payment_mode, p.verification_state ' +
      'FROM queue_entries q JOIN payment_records p ON p.appointment_id = q.appointment_id ' +
      'WHERE q.hospital_id = ? AND q.doctor_id = ? AND q.operating_date = ?'
    )
    .bind(session.hospital_id, doctorId, operatingDate)
    .all();

  const rows = queueRows.results || [];
  let completed = 0;
  let waiting = 0;
  let cancelled = 0;
  let absent = 0;
  let tokenPaise = 0;
  let balanceCollectedPaise = 0;
  let cashPaise = 0;
  let upiPaise = 0;
  let otherPaise = 0;

  for (const r of rows) {
    if (r.status === 'COMPLETED') completed++;
    else if (r.status === 'WAITING' || r.status === 'IN_CONSULTATION' || r.status === 'PAUSED') waiting++;
    else if (r.status === 'CANCELLED') cancelled++;
    else if (r.status === 'ABSENT') absent++;

    if (r.verification_state !== 'REFUNDED') {
      tokenPaise += Number(r.advance_paise || 0);
      const collected = (r.verification_state === 'COLLECTED' || r.verification_state === 'VERIFIED')
        ? Number(r.fee_paise || 0) - Number(r.balance_due_paise || 0)
        : Number(r.advance_paise || 0);
      if (r.verification_state === 'COLLECTED' || r.verification_state === 'VERIFIED') {
        balanceCollectedPaise += Math.max(0, Number(r.fee_paise || 0) - Number(r.advance_paise || 0));
      }
      if (r.payment_mode === 'CASH') cashPaise += collected;
      else if (r.payment_mode === 'UPI') upiPaise += collected;
      else if (r.payment_mode === 'OTHER') otherPaise += collected;
    }
  }
  const totalPaise = cashPaise + upiPaise + otherPaise;

  // Attempt Drive upload if this hospital has a Drive connection and PDF bytes were supplied
  const driveConn = await db
    .prepare('SELECT * FROM hospital_drive_connections WHERE hospital_id = ? AND status = ?')
    .bind(session.hospital_id, 'CONNECTED')
    .first();

  let driveBackupStatus = 'NOT_CONFIGURED';
  let driveFileId = null;
  let driveFolderPath = null;

  if (driveConn) {
    if (pdfBase64 && isDriveOAuthConfigured(env)) {
      try {
        const uploadRes = await uploadDailyRegisterPdfToHospitalDrive(
          env,
          {
            encryptedRefreshToken: driveConn.encrypted_refresh_token,
            hospitalFolderId: driveConn.root_folder_id,
            hospitalName: hospital.name,
            operatingDate,
            pdfBase64
          },
          fetchImpl
        );
        driveBackupStatus = 'UPLOADED';
        driveFileId = uploadRes.fileId;
        driveFolderPath = uploadRes.folderPath;
      } catch {
        driveBackupStatus = 'PENDING_RETRY';
      }
    } else {
      driveBackupStatus = 'PENDING_RETRY';
    }
  }

  const registerId = `reg_${randomHex(8)}`;
  const closureId = `cls_${randomHex(8)}`;
  const now = new Date().toISOString();

  await db
    .prepare(
      'INSERT INTO daily_registers (id, hospital_id, doctor_id, operating_date, total_bookings, completed_count, waiting_count, cancelled_count, absent_count, token_advance_paise, balance_collected_paise, cash_paise, upi_paise, other_paise, total_paise, local_pdf_filename, drive_file_id, drive_folder_path, drive_backup_status, closing_time_display, created_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
    )
    .bind(
      registerId,
      session.hospital_id,
      doctorId,
      operatingDate,
      rows.length,
      completed,
      waiting,
      cancelled,
      absent,
      tokenPaise,
      balanceCollectedPaise,
      cashPaise,
      upiPaise,
      otherPaise,
      totalPaise,
      localPdfFilename,
      driveFileId,
      driveFolderPath,
      driveBackupStatus,
      closingTimeDisplay,
      now
    )
    .run();

  await db
    .prepare(
      'INSERT INTO daily_closures (id, hospital_id, doctor_id, operating_date, idempotency_key, register_id, closed_by_staff_id, closed_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?, ?)'
    )
    .bind(closureId, session.hospital_id, doctorId, operatingDate, idempotencyKey, registerId, session.staff_user_id, now)
    .run();

  // Only reset active queue AFTER daily_registers & daily_closures are committed AND confirmation flag is true.
  // Payment records, hospitals, doctors, staff, settings, and daily registers remain preserved.
  if (confirmStartFresh) {
    await db
      .prepare('DELETE FROM queue_entries WHERE hospital_id = ? AND doctor_id = ? AND operating_date = ?')
      .bind(session.hospital_id, doctorId, operatingDate)
      .run();
  }

  await writeAuditLog(db, {
    hospitalId: session.hospital_id,
    actorStaffId: session.staff_user_id,
    actorName: session.full_name,
    actorRole: session.role_code,
    actionType: 'DAILY_REGISTER_CLOSED',
    entityType: 'daily_registers',
    entityId: registerId,
    summary: `Closed register ${operatingDate}; total=₹${Math.round(totalPaise / 100)}, drive=${driveBackupStatus}`
  });

  return jsonResponse({
    closed: true,
    registerId,
    driveBackupStatus,
    driveFileId,
    driveFolderPath,
    queueReset: confirmStartFresh,
    summary: {
      totalBookings: rows.length,
      completed,
      waiting,
      cancelled,
      absent,
      totalRupees: Math.round(totalPaise / 100)
    }
  }, 200, request, env);
}

async function handleCreateStaffAccount(request, db, env, session) {
  const body = await parseJson(request);
  const username = String(body.username || '').trim().toLowerCase();
  const fullName = String(body.fullName || '').trim();
  const roleCode = String(body.role || '').trim().toUpperCase();
  const password = String(body.password || '');

  if (!['ADMIN', 'DOCTOR', 'RECEPTIONIST'].includes(roleCode)) {
    return jsonResponse({ error: 'Invalid role' }, 400, request, env);
  }
  if (username.length < 3 || fullName.length < 2 || password.length < 8) {
    return jsonResponse({ error: 'username (>=3), fullName, and password (>=8) required' }, 400, request, env);
  }

  const { hash, salt } = await hashPassword(password);
  const staffId = `staff_${randomHex(8)}`;
  const now = new Date().toISOString();

  await db
    .prepare(
      'INSERT INTO staff_users (id, hospital_id, username, full_name, role_code, password_hash, password_salt, active, created_at, updated_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?, ?)'
    )
    .bind(staffId, session.hospital_id, username, fullName, roleCode, hash, salt, now, now)
    .run();

  await db
    .prepare(
      'INSERT INTO staff_permissions (staff_user_id, hospital_id, can_update_doctor_status, can_verify_upi, can_close_register, can_manage_staff, can_manage_drive) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?)'
    )
    .bind(
      staffId,
      session.hospital_id,
      body.canUpdateDoctorStatus || roleCode === 'DOCTOR' || roleCode === 'ADMIN' ? 1 : 0,
      body.canVerifyUpi || roleCode === 'ADMIN' ? 1 : 0,
      body.canCloseRegister || roleCode === 'ADMIN' ? 1 : 0,
      roleCode === 'ADMIN' ? 1 : 0,
      roleCode === 'ADMIN' ? 1 : 0
    )
    .run();

  return jsonResponse({ created: true, staffId, username, fullName, role: roleCode }, 201, request, env);
}

async function handleUpdateStaffPermissions(request, db, env, session) {
  const body = await parseJson(request);
  const staffUserId = String(body.staffUserId || '').trim();
  const target = await db
    .prepare('SELECT id FROM staff_users WHERE id = ? AND hospital_id = ?')
    .bind(staffUserId, session.hospital_id)
    .first();
  if (!target) {
    return jsonResponse({ error: 'Staff member not found in your hospital' }, 404, request, env);
  }
  await db
    .prepare(
      'UPDATE staff_permissions SET can_update_doctor_status = ?, can_verify_upi = ?, can_close_register = ? WHERE staff_user_id = ? AND hospital_id = ?'
    )
    .bind(
      body.canUpdateDoctorStatus ? 1 : 0,
      body.canVerifyUpi ? 1 : 0,
      body.canCloseRegister ? 1 : 0,
      staffUserId,
      session.hospital_id
    )
    .run();
  return jsonResponse({ updated: true }, 200, request, env);
}

async function handleUpdateHospitalSettings(request, db, env, session) {
  const body = await parseJson(request);
  const qrPayload = String(body.upiQrPayload || '').trim();
  if (qrPayload.length > 300000 || (qrPayload.startsWith('data:image/') && !/^data:image\/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$/.test(qrPayload))) {
    return jsonResponse({ error: 'Payment QR image is invalid or too large. Choose a smaller PNG, JPG, or WebP image.' }, 400, request, env);
  }
  const now = new Date().toISOString();
  await db
    .prepare(
      'UPDATE hospitals SET name = ?, branch_place = ?, address = ?, contact_number = ?, upi_id = ?, upi_recipient_name = ?, upi_qr_payload = ?, consultation_fee_paise = ?, default_token_advance_paise = ?, minimum_booking_payment_paise = ?, updated_at = ? WHERE id = ?'
    )
    .bind(
      String(body.name || '').trim(),
      String(body.branchPlace || '').trim(),
      String(body.address || '').trim(),
      String(body.contactNumber || '').trim(),
      String(body.upiId || '').trim(),
      String(body.upiRecipientName || '').trim(),
      qrPayload,
      Math.max(0, Number(body.consultationFeeRupees || 0) * 100),
      Math.max(0, Number(body.defaultTokenAdvanceRupees || 0) * 100),
      Math.max(1, Number(body.minimumBookingPaymentRupees || 100)) * 100,
      now,
      session.hospital_id
    )
    .run();

  if (body.retentionPolicyDays !== undefined) {
    await db
      .prepare('UPDATE hospital_settings SET retention_policy_days = ?, updated_at = ? WHERE hospital_id = ?')
      .bind(Math.max(30, Number(body.retentionPolicyDays)), now, session.hospital_id)
      .run();
  }
  return jsonResponse({ updated: true }, 200, request, env);
}

async function handleUpdateDoctorProfile(request, db, env, session) {
  const body = await parseJson(request);
  const doctorId = String(body.doctorId || '').trim();
  const now = new Date().toISOString();
  await db
    .prepare(
      'UPDATE doctors SET name = ?, speciality = ?, publish_contact_to_patients = ?, avg_consult_minutes = ?, updated_at = ? WHERE id = ? AND hospital_id = ?'
    )
    .bind(
      String(body.name || '').trim(),
      String(body.speciality || '').trim(),
      body.publishContactToPatients ? 1 : 0,
      Math.max(5, Number(body.avgConsultMinutes || 12)),
      now,
      doctorId,
      session.hospital_id
    )
    .run();
  return jsonResponse({ updated: true }, 200, request, env);
}

async function handleDriveOAuthCallback(url, db, env, fetchImpl) {
  const code = url.searchParams.get('code');
  const stateToken = url.searchParams.get('state');
  const state = await verifyDriveOAuthState(stateToken, env);
  if (!code || !state) {
    return new Response('Invalid or expired Google Drive OAuth state.', { status: 400 });
  }
  const hospital = await db.prepare('SELECT id, name FROM hospitals WHERE id = ?').bind(state.hospitalId).first();
  if (!hospital) {
    return new Response('Hospital not found.', { status: 404 });
  }

  const connected = await exchangeCodeAndConnectDrive(
    env,
    { code, hospitalName: hospital.name },
    fetchImpl
  );
  const now = new Date().toISOString();

  await db
    .prepare(
      'INSERT INTO hospital_drive_connections (id, hospital_id, google_email, encrypted_refresh_token, root_folder_id, status, connected_by_staff_id, connected_at, updated_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) ' +
      'ON CONFLICT(hospital_id) DO UPDATE SET ' +
      'google_email = excluded.google_email, encrypted_refresh_token = excluded.encrypted_refresh_token, ' +
      'root_folder_id = excluded.root_folder_id, status = ?, connected_by_staff_id = excluded.connected_by_staff_id, updated_at = excluded.updated_at'
    )
    .bind(
      `drv_${randomHex(8)}`,
      hospital.id,
      connected.googleEmail,
      connected.encryptedRefreshToken,
      connected.hospitalFolderId,
      'CONNECTED',
      state.staffUserId || null,
      now,
      now,
      'CONNECTED'
    )
    .run();

  return new Response(
    `<!doctype html><html><body style="font-family:sans-serif;background:#F6F4EE;color:#183B43;padding:24px;">` +
    `<h2>Google Drive Connected</h2><p>Hospital folder created under <b>DOCTOR APPOINTMENTS / ${escapeHtml(hospital.name)}</b> for ${escapeHtml(connected.googleEmail)}.</p>` +
    `<p>You may now close this window and return to DOCTOR APPOINTMENTS.</p>` +
    `<p style="font-size:12px;color:#5A6569;margin-top:32px;">Developed by www.svanamsofts.com - Vijayapura</p></body></html>`,
    { status: 200, headers: { 'Content-Type': 'text/html; charset=utf-8' } }
  );
}

async function handleRetryDriveUpload(request, db, env, session, fetchImpl) {
  const body = await parseJson(request);
  const registerId = String(body.registerId || '').trim();
  const pdfBase64 = String(body.pdfBase64 || '').trim();
  if (!registerId || !pdfBase64) {
    return jsonResponse({ error: 'registerId and pdfBase64 required' }, 400, request, env);
  }
  const reg = await db
    .prepare('SELECT * FROM daily_registers WHERE id = ? AND hospital_id = ?')
    .bind(registerId, session.hospital_id)
    .first();
  if (!reg) {
    return jsonResponse({ error: 'Register not found in your hospital' }, 404, request, env);
  }
  const driveConn = await db
    .prepare('SELECT * FROM hospital_drive_connections WHERE hospital_id = ? AND status = ?')
    .bind(session.hospital_id, 'CONNECTED')
    .first();
  if (!driveConn) {
    return jsonResponse({ error: 'Google Drive is not connected for this hospital' }, 400, request, env);
  }
  const hospital = await db.prepare('SELECT name FROM hospitals WHERE id = ?').bind(session.hospital_id).first();
  const uploaded = await uploadDailyRegisterPdfToHospitalDrive(
    env,
    {
      encryptedRefreshToken: driveConn.encrypted_refresh_token,
      hospitalFolderId: driveConn.root_folder_id,
      hospitalName: hospital.name,
      operatingDate: reg.operating_date,
      pdfBase64
    },
    fetchImpl
  );
  await db
    .prepare('UPDATE daily_registers SET drive_file_id = ?, drive_folder_path = ?, drive_backup_status = ? WHERE id = ? AND hospital_id = ?')
    .bind(uploaded.fileId, uploaded.folderPath, 'UPLOADED', registerId, session.hospital_id)
    .run();
  return jsonResponse({ uploaded: true, ...uploaded }, 200, request, env);
}

async function handleDisconnectDrive(request, db, env, session, fetchImpl) {
  const conn = await db
    .prepare('SELECT encrypted_refresh_token FROM hospital_drive_connections WHERE hospital_id = ?')
    .bind(session.hospital_id)
    .first();
  if (conn?.encrypted_refresh_token) {
    await revokeDriveConnection(env, conn.encrypted_refresh_token, fetchImpl);
  }
  await db.prepare('DELETE FROM hospital_drive_connections WHERE hospital_id = ?').bind(session.hospital_id).run();
  return jsonResponse({ disconnected: true }, 200, request, env);
}

async function handleGetUsageMetrics(request, db, env, session) {
  const appts = await db.prepare('SELECT COUNT(*) AS cnt FROM appointments WHERE hospital_id = ?').bind(session.hospital_id).first();
  const queue = await db.prepare('SELECT COUNT(*) AS cnt FROM queue_entries WHERE hospital_id = ?').bind(session.hospital_id).first();
  const logs = await db.prepare('SELECT COUNT(*) AS cnt FROM audit_logs WHERE hospital_id = ?').bind(session.hospital_id).first();
  const registers = await db.prepare('SELECT COUNT(*) AS cnt FROM daily_registers WHERE hospital_id = ?').bind(session.hospital_id).first();
  const threshold = Number(env.D1_SOFT_ROW_WARNING_THRESHOLD || 400000);
  const totalRows = Number(appts?.cnt || 0) + Number(queue?.cnt || 0) + Number(logs?.cnt || 0) + Number(registers?.cnt || 0);

  return jsonResponse({
    hospitalId: session.hospital_id,
    appointmentsCount: Number(appts?.cnt || 0),
    activeQueueCount: Number(queue?.cnt || 0),
    auditLogsCount: Number(logs?.cnt || 0),
    savedRegistersCount: Number(registers?.cnt || 0),
    softThreshold: threshold,
    approachingThreshold: totalRows >= threshold * 0.8
  }, 200, request, env);
}

async function recalculateAndPersistQueue(db, { hospitalId, doctorId, operatingDate }) {
  const doc = await db.prepare('SELECT avg_consult_minutes FROM doctors WHERE id = ? AND hospital_id = ?').bind(doctorId, hospitalId).first();
  const avail = await db
    .prepare('SELECT * FROM doctor_availability WHERE hospital_id = ? AND doctor_id = ? AND operating_date <= ? AND end_date >= ? ORDER BY CASE WHEN operating_date = ? AND end_date = ? THEN 0 ELSE 1 END, updated_at DESC LIMIT 1')
    .bind(hospitalId, doctorId, operatingDate, operatingDate, operatingDate, operatingDate)
    .first();
  let entriesRes;
  try {
    entriesRes = await db.prepare(
      'SELECT q.id, q.queue_number, q.status, q.is_emergency_priority, q.is_priority_return, a.arrival_window, a.session_id, a.session_start_minutes, a.session_end_minutes ' +
      'FROM queue_entries q JOIN appointments a ON a.id = q.appointment_id ' +
      'WHERE q.hospital_id = ? AND q.doctor_id = ? AND q.operating_date = ?'
    ).bind(hospitalId, doctorId, operatingDate).all();
  } catch (schemaError) {
    if (!String(schemaError?.message || '').includes('session_id')) throw schemaError;
    entriesRes = await db.prepare(
      'SELECT q.id, q.queue_number, q.status, q.is_emergency_priority, q.is_priority_return, a.arrival_window ' +
      'FROM queue_entries q JOIN appointments a ON a.id = q.appointment_id ' +
      'WHERE q.hospital_id = ? AND q.doctor_id = ? AND q.operating_date = ?'
    ).bind(hospitalId, doctorId, operatingDate).all();
  }

  const updates = recalculateQueueEstimates({
    entries: entriesRes.results || [],
    avgConsultMinutes: Number(doc?.avg_consult_minutes || 12),
    delayMinutes: Number(avail?.delay_minutes || 0),
    breakActive: Number(avail?.break_active || 0) === 1,
    breakMinutes: Number(avail?.break_minutes || 0),
    chamberStatus: avail?.chamber_status || 'NOT_CONFIRMED',
    currentClockMinutes: indiaClockMinutes()
  });

  const now = new Date().toISOString();
  for (const u of updates) {
    await db
      .prepare('UPDATE queue_entries SET estimated_consult_minutes = ?, updated_at = ? WHERE id = ? AND hospital_id = ?')
      .bind(u.estimated_consult_minutes, now, u.id, hospitalId)
      .run();
  }
}

async function writeAuditLog(db, { hospitalId, actorStaffId, actorName, actorRole, actionType, entityType, entityId, summary }) {
  await db
    .prepare(
      'INSERT INTO audit_logs (id, hospital_id, actor_staff_id, actor_name, actor_role, action_type, entity_type, entity_id, summary, created_at) ' +
      'VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
    )
    .bind(`aud_${randomHex(8)}`, hospitalId, actorStaffId || null, actorName, actorRole, actionType, entityType, entityId, summary, new Date().toISOString())
    .run();
}

async function fetchJoinedBookingByWhere(db, whereSql, params) {
  try {
    return await db
      .prepare(
        'SELECT a.*, q.queue_number, q.status, q.estimated_consult_minutes, ' +
        'q.issued_timing_label, q.consult_started_at, q.consult_ended_at, q.actual_duration_seconds, ' +
        'q.alert_status, q.alert_turn_key, q.last_alerted_at, q.alert_acknowledged_at, ' +
        'p.fee_paise, p.advance_paise, p.balance_due_paise, p.payment_mode, p.verification_state ' +
        'FROM appointments a ' +
        'JOIN queue_entries q ON q.appointment_id = a.id ' +
        'JOIN payment_records p ON p.appointment_id = a.id ' +
        `WHERE ${whereSql}`
      )
      .bind(...params)
      .first();
  } catch (err) {
    if (!String(err?.message || '').includes('issued_timing_label')) throw err;
    return await db
      .prepare(
        'SELECT a.*, q.queue_number, q.status, q.estimated_consult_minutes, p.fee_paise, p.advance_paise, p.balance_due_paise, p.payment_mode, p.verification_state ' +
        'FROM appointments a ' +
        'JOIN queue_entries q ON q.appointment_id = a.id ' +
        'JOIN payment_records p ON p.appointment_id = a.id ' +
        `WHERE ${whereSql}`
      )
      .bind(...params)
      .first();
  }
}

async function reevaluateActiveTurnAlerts(db, { hospitalId, doctorId, operatingDate, now }) {
  try {
    const active = await db
      .prepare(
        'SELECT appointment_id, consult_started_at FROM queue_entries ' +
        'WHERE hospital_id = ? AND doctor_id = ? AND operating_date = ? AND status = ? LIMIT 1'
      )
      .bind(hospitalId, doctorId, operatingDate, 'IN_CONSULTATION')
      .first();
    if (!active) return [];
    const turnKey = `turn:${active.appointment_id}:${active.consult_started_at || ''}`;
    return await dispatchNextThreeAlerts(db, { hospitalId, doctorId, operatingDate, turnKey, now });
  } catch (err) {
    if (String(err?.message || '').includes('consult_started_at')) return [];
    throw err;
  }
}

async function dispatchNextThreeAlerts(db, { hospitalId, doctorId, operatingDate, turnKey, now }) {
  let rowsRes;
  try {
    rowsRes = await db
      .prepare(
        'SELECT q.id, q.appointment_id, q.queue_number, q.status, q.is_emergency_priority, q.is_priority_return, q.alert_status, q.alert_turn_key, ' +
        'a.booking_ref, pat.full_name ' +
        'FROM queue_entries q ' +
        'JOIN appointments a ON a.id = q.appointment_id ' +
        'JOIN patients pat ON pat.id = a.patient_id ' +
        'WHERE q.hospital_id = ? AND q.doctor_id = ? AND q.operating_date = ?'
      )
      .bind(hospitalId, doctorId, operatingDate)
      .all();
  } catch (err) {
    if (String(err?.message || '').includes('alert_turn_key')) return [];
    throw err;
  }

  const nextThree = selectNextEligiblePatients(rowsRes.results || [], 3);
  const dispatched = [];

  for (const target of nextThree) {
    if (target.alert_turn_key === turnKey && (target.alert_status === 'SENT' || target.alert_status === 'DELIVERED')) {
      continue;
    }

    await db
      .prepare(
        'UPDATE queue_entries SET alert_status = ?, alert_turn_key = ?, last_alerted_at = ?, alert_acknowledged_at = NULL, updated_at = ? ' +
        'WHERE id = ? AND hospital_id = ?'
      )
      .bind('SENT', turnKey, now, now, target.id, hospitalId)
      .run();

    try {
      await db
        .prepare(
          'INSERT INTO queue_alerts (id, hospital_id, doctor_id, operating_date, appointment_id, booking_ref, queue_number, patient_name, turn_key, channel, message_text, status, created_at, updated_at) ' +
          'VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ' +
          'ON CONFLICT(appointment_id, turn_key) DO NOTHING'
        )
        .bind(
          `alr_${randomHex(8)}`,
          hospitalId,
          doctorId,
          operatingDate,
          target.appointment_id,
          target.booking_ref,
          Number(target.queue_number),
          target.full_name,
          turnKey,
          'IN_APP_KANNADA_VOICE',
          KANNADA_QUEUE_ALERT_MESSAGE,
          'SENT',
          now,
          now
        )
        .run();
    } catch (err) {
      if (!String(err?.message || '').includes('queue_alerts')) throw err;
    }

    dispatched.push({
      appointmentId: target.appointment_id,
      bookingRef: target.booking_ref,
      queueNumber: Number(target.queue_number),
      patientName: target.full_name,
      alertStatus: 'SENT',
      turnKey,
      messageText: KANNADA_QUEUE_ALERT_MESSAGE
    });
  }

  return dispatched;
}

function formatBookingResponse(row) {
  return {
    id: row.id,
    bookingRef: row.booking_ref,
    qrVerificationToken: row.qr_verification_token,
    createdAt: row.created_at || null,
    operatingDate: row.operating_date,
    arrivalWindow: row.arrival_window,
    sessionName: row.session_name || '',
    sessionStartMinutes: Number(row.session_start_minutes || 0),
    sessionEndMinutes: Number(row.session_end_minutes || 0),
    issuedTimingLabel: row.issued_timing_label || row.session_name || '',
    bookingType: row.booking_type,
    queueNumber: Number(row.queue_number) > 0 ? Number(row.queue_number) : null,
    bookingStatus: Number(row.queue_number) > 0 ? 'CONFIRMED' : 'AWAITING_PAYMENT',
    status: row.status,
    estimatedConsultMinutes: Number(row.estimated_consult_minutes),
    consultStartedAt: row.consult_started_at || null,
    consultEndedAt: row.consult_ended_at || null,
    actualDurationSeconds: Number(row.actual_duration_seconds || 0),
    alertStatus: row.alert_status || 'NONE',
    alertTurnKey: row.alert_turn_key || '',
    lastAlertedAt: row.last_alerted_at || null,
    alertAcknowledgedAt: row.alert_acknowledged_at || null,
    kannadaVoiceMessage: KANNADA_QUEUE_ALERT_MESSAGE,
    feeRupees: Math.round(Number(row.fee_paise) / 100),
    tokenPaidRupees: Math.round(Number(row.advance_paise) / 100),
    balanceDueRupees: Math.round(Number(row.balance_due_paise) / 100),
    paymentMode: row.payment_mode,
    verificationState: row.verification_state
  };
}

async function parseJson(request) {
  try {
    return await request.json();
  } catch {
    return {};
  }
}

function escapeHtml(str) {
  return String(str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function corsHeadersFor(request, env) {
  const origin = request.headers.get('Origin') || '';
  const allowed = String(env.ALLOWED_ORIGINS || '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
  const headers = {
    'Access-Control-Allow-Methods': 'GET, POST, PUT, DELETE, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type, Authorization, X-Bootstrap-Secret',
    'X-Content-Type-Options': 'nosniff',
    'X-Frame-Options': 'DENY'
  };
  if (origin && allowed.includes(origin)) {
    headers['Access-Control-Allow-Origin'] = origin;
    headers['Vary'] = 'Origin';
  }
  return headers;
}

function handleCorsPreflight(request, env) {
  return new Response(null, { status: 204, headers: corsHeadersFor(request, env) });
}

function jsonResponse(payload, status, request, env) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      ...corsHeadersFor(request, env)
    }
  });
}
