import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { createWorkerHandler } from '../src/worker.mjs';
import { checkAvailabilityForBooking } from '../src/queueEngine.mjs';

function createD1Adapter(sqliteDb) {
  return {
    async batch(statements) {
      sqliteDb.exec('BEGIN');
      try {
        const results = statements.map((statement) => {
          const sql = statement.sql;
          const args = statement.args || [];
          const info = sqliteDb.prepare(sql).run(...args);
          return { success: true, meta: { changes: info.changes } };
        });
        sqliteDb.exec('COMMIT');
        return results;
      } catch (error) {
        sqliteDb.exec('ROLLBACK');
        throw error;
      }
    },
    prepare(sql) {
      const stmt = sqliteDb.prepare(sql);
      let bound = [];
      return {
        sql,
        args: [],
        bind(...args) {
          bound = args;
          this.args = args;
          return this;
        },
        async first() {
          return stmt.get(...bound) || null;
        },
        async all() {
          return { results: stmt.all(...bound) };
        },
        async run() {
          const info = stmt.run(...bound);
          return { success: true, meta: { changes: info.changes } };
        }
      };
    }
  };
}

function setupTestEnv({ fetchImpl = fetch, withGoogleOAuth = true, withBootstrapSecret = true, singleHospitalMode = false, seedClinics = true, licensingUnavailable = false, testOperatingDate = '2026-12-01' } = {}) {
  const sqlite = new DatabaseSync(':memory:');
  const schemaSql = fs.readFileSync(path.resolve('migrations/0001_initial_schema.sql'), 'utf8');
  const rolesMigration = fs.readFileSync(path.resolve('migrations/0002_seed_pilot_clinic.sql'), 'utf8');
  const testSeedSql = fs.readFileSync(path.resolve('tests/fixtures/seed_test_clinics.sql'), 'utf8');
  const chamberStatusMigration = fs.readFileSync(path.resolve('migrations/0003_explicit_unconfirmed_chamber_status.sql'), 'utf8');
  const consultationSessionsMigration = fs.readFileSync(path.resolve('migrations/0004_clinic_consultation_sessions.sql'), 'utf8');
  const hospitalUpiQrMigration = fs.readFileSync(path.resolve('migrations/0005_hospital_upi_qr.sql'), 'utf8');
  const timerAlertsMigration = fs.readFileSync(path.resolve('migrations/0006_appointments_timer_alerts.sql'), 'utf8');
  const registrationCodesMigration = fs.readFileSync(path.resolve('migrations/0007_clinic_registration_codes.sql'), 'utf8');
  const priorityReturnMigration = fs.readFileSync(path.resolve('migrations/0008_priority_return_queue.sql'), 'utf8');
  const minimumBookingPaymentMigration = fs.readFileSync(path.resolve('migrations/0009_minimum_booking_payment.sql'), 'utf8');
  sqlite.exec(schemaSql);
  sqlite.exec(rolesMigration);
  sqlite.exec(chamberStatusMigration);
  sqlite.exec(consultationSessionsMigration);
  sqlite.exec(hospitalUpiQrMigration);
  sqlite.exec(timerAlertsMigration);
  sqlite.exec(registrationCodesMigration);
  sqlite.exec(priorityReturnMigration);
  sqlite.exec(minimumBookingPaymentMigration);
  if (seedClinics) {
    sqlite.exec(testSeedSql);
    // Booking-flow integration tests use an explicitly published active status for the pilot date.
    sqlite.exec(`INSERT INTO doctor_availability (id, hospital_id, doctor_id, operating_date, end_date, location_status, chamber_status, schedule_visible, is_holiday_or_leave, break_active, break_minutes, delay_minutes, blocked_reason, updated_at) VALUES ('test_avail_vjp_20261201', 'hosp_vijayapura_01', 'doc_kulkarni_01', '2026-12-01', '2026-12-01', 'IN_TOWN', 'IN_CHAMBER_ACTIVE', 1, 0, 0, 0, 0, '', '2026-12-01T00:00:00Z')`);
  }

  const env = {
    DB: createD1Adapter(sqlite),
    NODE_ENV: 'test',
    TEST_OPERATING_DATE: testOperatingDate,
    SESSION_SIGNING_SECRET: 'test-session-signing-secret-32-bytes-minimum',
    DRIVE_TOKEN_ENCRYPTION_KEY: 'test-drive-aes-encryption-key-32bytes',
    ...(withBootstrapSecret ? { BOOTSTRAP_SETUP_SECRET: 'test-bootstrap-secret-with-32-characters' } : {}),
    ALLOWED_ORIGINS: 'https://doctorvisit.pages.dev',
    APP_BASE_URL: 'https://doctorvisit.pages.dev',
    D1_SOFT_ROW_WARNING_THRESHOLD: '400000',
    ...(singleHospitalMode ? { SINGLE_HOSPITAL_MODE: 'true' } : {}),
    ...(withGoogleOAuth
      ? {
          GOOGLE_OAUTH_CLIENT_ID: 'test-client-id.apps.googleusercontent.com',
          GOOGLE_OAUTH_CLIENT_SECRET: 'test-client-secret',
          GOOGLE_OAUTH_REDIRECT_URI: 'https://api.doctorvisit.test/api/oauth/google-drive/callback'
        }
      : {})
  };

  const licenseRecords = new Map();
  const routedFetch = async (input, init = {}) => {
    const target = new URL(String(input));
    if (target.hostname === 'licensing.test') {
      if (licensingUnavailable) return new Response(JSON.stringify({ error: 'SERVICE_UNAVAILABLE' }), { status: 503 });
      const statusPrefix = '/v1/internal/clinics/';
      const statusClinicId = target.pathname.startsWith(statusPrefix) && target.pathname.endsWith('/status')
        ? target.pathname.slice(statusPrefix.length, -'/status'.length)
        : '';
      if (/^[A-Za-z0-9_-]+$/.test(statusClinicId) && (init.method || 'GET') === 'GET') {
        const row = licenseRecords.get(statusClinicId);
        if (!row) return new Response(JSON.stringify({ found: false, status: 'NOT_REGISTERED' }), { status: 200 });
        const expired = row.status !== 'PAID' && Date.parse(row.expiresAt) <= Date.now();
        return new Response(JSON.stringify({ found: true, clinicId: statusClinicId, status: expired ? 'EXPIRED' : row.status, expiresAt: row.expiresAt, daysRemaining: expired ? 0 : Math.ceil((Date.parse(row.expiresAt)-Date.now())/86400000) }), { status: 200 });
      }
      if (target.pathname === '/v1/internal/clinics/register' && init.method === 'POST') {
        const body = JSON.parse(String(init.body || '{}'));
        if (!licenseRecords.has(body.clinicId)) {
          const started = new Date().toISOString();
          licenseRecords.set(body.clinicId, { status: 'TRIAL', trialStartedAt: started, expiresAt: new Date(Date.now()+90*86400000).toISOString() });
        }
        return new Response(JSON.stringify({ found: true, license: licenseRecords.get(body.clinicId) }), { status: 201 });
      }
      return new Response(JSON.stringify({ error: 'NOT_FOUND' }), { status: 404 });
    }
    return fetchImpl(input, init);
  };
  const worker = createWorkerHandler({ fetchImpl: routedFetch });
  Object.assign(env, {
    LICENSING_SERVICE_URL: 'https://licensing.test',
    LICENSE_ISSUER_SECRET: 'test-license-issuer-secret-at-least-32'
  });
  const callApi = async (method, urlPath, { body = null, token = null, bootstrapHeader = true } = {}) => {
    const headers = { 'Origin': 'https://doctorvisit.pages.dev' };
    if (body !== null) headers['Content-Type'] = 'application/json';
    if (token) headers['Authorization'] = `Bearer ${token}`;
    if (['/api/auth/bootstrap-admin', '/api/owner/registration-codes'].includes(urlPath) && bootstrapHeader) headers['X-Bootstrap-Secret'] = env.BOOTSTRAP_SETUP_SECRET;
    const requestBody = method === 'POST' && urlPath === '/api/public/bookings' && body !== null
      ? { ...body, bookingPaymentRupees: body.bookingPaymentRupees ?? 100 }
      : body;
    const req = new Request(`https://api.doctorvisit.test${urlPath}`, {
      method,
      headers,
      body: requestBody !== null ? JSON.stringify(requestBody) : undefined
    });
    const res = await worker.fetch(req, env);
    const text = await res.text();
    let json = null;
    try { json = JSON.parse(text); } catch { json = text; }
    return { status: res.status, json, headers: res.headers };
  };

  return { sqlite, env, worker, callApi, licenseRecords };
}




test('Health endpoint identifies a dedicated single-hospital Worker', async () => {
  const shared = setupTestEnv({ seedClinics: false });
  const dedicated = setupTestEnv({ singleHospitalMode: true, seedClinics: false });

  const sharedHealth = await shared.callApi('GET', '/api/health');
  const dedicatedHealth = await dedicated.callApi('GET', '/api/health');

  assert.equal(sharedHealth.status, 200);
  assert.equal(sharedHealth.json.ok, true);
  assert.equal(sharedHealth.json.singleHospitalMode, false);
  assert.equal(dedicatedHealth.status, 200);
  assert.equal(dedicatedHealth.json.singleHospitalMode, true);
});

test('Clinic registration codes require the private owner authorization header', async () => {
  const { callApi } = setupTestEnv();
  const denied = await callApi('POST', '/api/owner/registration-codes', {
    bootstrapHeader: false,
    body: { expiresInDays: 7 }
  });
  assert.equal(denied.status, 403);
  assert.equal(denied.json.code, undefined);

  const issued = await callApi('POST', '/api/owner/registration-codes', {
    body: { expiresInDays: 7 }
  });
  assert.equal(issued.status, 201);
  assert.match(issued.json.code, /^DAP-[A-Z0-9]{10,16}$/);
  assert.equal(issued.json.expiresInDays, 7);
});

test('Clinic registration consumes an invitation once and creates an isolated clinic administrator', async () => {
  const { callApi, sqlite } = setupTestEnv();
  const issued = await callApi('POST', '/api/owner/registration-codes', {
    body: { expiresInDays: 7 }
  });
  assert.equal(issued.status, 201);

  const registrationBody = {
    code: issued.json.code,
    clinicName: 'Sri Sai Clinic',
    branchPlace: 'Vijayapura',
    contactNumber: '+91 9876543210',
    username: 'sai_doctor',
    fullName: 'Dr Sai Kumar',
    password: 'ClinicPassword#2026'
  };
  const registered = await callApi('POST', '/api/auth/register-clinic', { body: registrationBody });
  assert.equal(registered.status, 201);
  assert.ok(registered.json.token);
  assert.equal(registered.json.staff.role, 'ADMIN');
  assert.equal(registered.json.staff.username, 'sai_doctor');
  assert.equal(registered.json.clinic.name, 'Sri Sai Clinic');
  const storedLink = sqlite.prepare('SELECT booking_link FROM hospitals WHERE id = ?')
    .get(registered.json.clinic.id).booking_link;
  assert.match(storedLink, /^https:\/\/doctorvisit\.pages\.dev\/\?api=https%3A%2F%2Fapi\.doctorvisit\.test&hospital=hosp_/);
  assert.equal(registered.json.setupRequired, true);

  const clinicCount = sqlite.prepare('SELECT COUNT(*) AS total FROM hospitals WHERE id = ?')
    .get(registered.json.clinic.id).total;
  assert.equal(clinicCount, 1);
  const doctorCount = sqlite.prepare('SELECT COUNT(*) AS total FROM doctors WHERE hospital_id = ?')
    .get(registered.json.clinic.id).total;
  assert.equal(doctorCount, 1);

  const replay = await callApi('POST', '/api/auth/register-clinic', { body: registrationBody });
  assert.equal(replay.status, 403);

  const login = await callApi('POST', '/api/auth/login', {
    body: {
      hospitalId: registered.json.clinic.id,
      username: 'sai_doctor',
      password: 'ClinicPassword#2026'
    }
  });
  assert.equal(login.status, 200);
  assert.equal(login.json.staff.hospitalId, registered.json.clinic.id);
});


test('Dedicated hospital Worker allows only one active invitation and one clinic', async () => {
  const { callApi, sqlite } = setupTestEnv({ singleHospitalMode: true, seedClinics: false });
  const issued = await callApi('POST', '/api/owner/registration-codes', {
    body: { expiresInDays: 7 }
  });
  assert.equal(issued.status, 201);

  const duplicateInvite = await callApi('POST', '/api/owner/registration-codes', {
    body: { expiresInDays: 7 }
  });
  assert.equal(duplicateInvite.status, 409);

  const registered = await callApi('POST', '/api/auth/register-clinic', {
    body: {
      code: issued.json.code,
      clinicName: 'Dedicated Clinic',
      branchPlace: 'Vijayapura',
      contactNumber: '+91 9876543210',
      username: 'dedicated_admin',
      fullName: 'Dr Dedicated',
      password: 'ClinicPassword#2026'
    }
  });
  assert.equal(registered.status, 201);
  assert.equal(sqlite.prepare('SELECT COUNT(*) AS total FROM hospitals').get().total, 1);

  const secondInvite = await callApi('POST', '/api/owner/registration-codes', {
    body: { expiresInDays: 7 }
  });
  assert.equal(secondInvite.status, 409);
});

test('Public directory inherits an earlier published status but does not invent one', async () => {
  const { callApi } = setupTestEnv();
  const result = await callApi('GET', '/api/public/hospitals');
  assert.equal(result.status, 200);
  const previouslyPublished = result.json.doctors.find(item => item.id === 'doc_kulkarni_01');
  assert.ok(previouslyPublished);
  assert.equal(previouslyPublished.locationStatus, 'IN_TOWN');
  assert.equal(previouslyPublished.chamberStatus, 'IN_CHAMBER_ACTIVE');

  const neverPublished = result.json.doctors.find(item => item.id === 'doc_patil_02');
  assert.ok(neverPublished);
  assert.equal(neverPublished.locationStatus, 'NOT_CONFIRMED');
  assert.equal(neverPublished.chamberStatus, 'NOT_CONFIRMED');
});

test('Hospital administrator can replace UPI details and payment QR without changing booking QR', async () => {
  const { callApi } = setupTestEnv();
  const claim = await callApi('POST', '/api/auth/bootstrap-admin', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      username: 'upi_admin',
      fullName: 'Clinic Admin',
      password: 'StrongPassword#2026'
    }
  });
  assert.equal(claim.status, 201);

  const update = await callApi('PUT', '/api/admin/hospital', {
    token: claim.json.token,
    body: {
      name: 'Sri Siddheshwara Clinic',
      branchPlace: 'Station Road, Vijayapura',
      address: 'Near Gandhi Chowk, Vijayapura',
      contactNumber: '+91 8352 250142',
      upiId: 'newclinic@sbi',
      upiRecipientName: 'Clinic New Account',
      upiQrPayload: 'upi://pay?pa=newclinic@sbi&pn=Clinic%20New%20Account',
      consultationFeeRupees: 350,
      defaultTokenAdvanceRupees: 100,
      retentionPolicyDays: 365
    }
  });
  assert.equal(update.status, 200);

  const directory = await callApi('GET', '/api/public/hospitals');
  assert.equal(directory.status, 200);
  const hospital = directory.json.hospitals.find(item => item.id === 'hosp_vijayapura_01');
  assert.equal(hospital.upiId, 'newclinic@sbi');
  assert.equal(hospital.upiRecipientName, 'Clinic New Account');
  assert.equal(hospital.upiQrPayload, 'upi://pay?pa=newclinic@sbi&pn=Clinic%20New%20Account');
  assert.match(hospital.qrPayload, /^DOCTORAPPOINTMENTS:HOSPITAL:/);
});

test('Patient booking does not require chamber consultation confirmation', () => {
  const result = checkAvailabilityForBooking({
    schedule_visible: 1,
    is_holiday_or_leave: 0,
    location_status: 'IN_TOWN',
    chamber_status: 'NOT_CONFIRMED'
  }, {}, false);
  assert.equal(result.allowed, true);
});

test('Patient booking can proceed when no separate chamber-status row exists', () => {
  assert.equal(checkAvailabilityForBooking(null, {}, false).allowed, true);
  assert.equal(checkAvailabilityForBooking(null, {}, true).allowed, true);
});

test('Sunday clinic holiday blocks bookings unless receptionist explicitly opens that date', async () => {
  const { callApi } = setupTestEnv({ testOperatingDate: '2026-12-05' });
  const sunday = '2026-12-06';
  const bookingBody = {
    hospitalId: 'hosp_vijayapura_01',
    doctorId: 'doc_kulkarni_01',
    operatingDate: sunday,
    patientName: 'Sunday Patient',
    mobileNumber: '9876543210',
    villagePlace: 'Vijayapura'
  };

  const closedBooking = await callApi('POST', '/api/public/bookings', { body: bookingBody });
  assert.equal(closedBooking.status, 409);
  assert.equal(closedBooking.json.error, 'CLINIC_SUNDAY_HOLIDAY');

  const admin = await callApi('POST', '/api/auth/bootstrap-admin', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      username: 'sunday_admin',
      fullName: 'Sunday Admin',
      password: 'StrongPassword#2026'
    }
  });
  assert.equal(admin.status, 201);

  const opened = await callApi('POST', '/api/staff/doctor/availability', {
    token: admin.json.token,
    body: {
      doctorId: 'doc_kulkarni_01',
      startDate: sunday,
      endDate: sunday,
      scheduleVisible: true,
      isHolidayOrLeave: false,
      locationStatus: 'IN_TOWN',
      blockedReason: 'Receptionist marked Sunday as working'
    }
  });
  assert.equal(opened.status, 200);

  const workingSundayBooking = await callApi('POST', '/api/public/bookings', { body: bookingBody });
  assert.equal(workingSundayBooking.status, 201);
  assert.equal(workingSundayBooking.json.booking.operatingDate, sunday);
});

test('Doctor-declared return date automatically reopens patient booking after unavailable days', async () => {
  const { callApi } = setupTestEnv({ testOperatingDate: '2026-12-04' });
  const admin = await callApi('POST', '/api/auth/bootstrap-admin', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      username: 'return_admin',
      fullName: 'Return Admin',
      password: 'StrongPassword#2026'
    }
  });
  assert.equal(admin.status, 201);

  const unavailable = await callApi('POST', '/api/staff/doctor/availability', {
    token: admin.json.token,
    body: {
      doctorId: 'doc_kulkarni_01',
      startDate: '2026-12-04',
      endDate: '2026-12-04',
      scheduleVisible: false,
      isHolidayOrLeave: true,
      locationStatus: 'OUT_OF_STATION',
      blockedReason: 'Doctor unavailable'
    }
  });
  assert.equal(unavailable.status, 200);

  const returnDate = await callApi('POST', '/api/staff/doctor/availability', {
    token: admin.json.token,
    body: {
      doctorId: 'doc_kulkarni_01',
      startDate: '2026-12-05',
      endDate: '2027-12-05',
      scheduleVisible: true,
      isHolidayOrLeave: false,
      locationStatus: 'IN_TOWN',
      blockedReason: 'Doctor available from this date'
    }
  });
  assert.equal(returnDate.status, 200);

  const bookingBody = {
    hospitalId: 'hosp_vijayapura_01',
    doctorId: 'doc_kulkarni_01',
    operatingDate: '2026-12-04',
    patientName: 'Return Date Patient',
    mobileNumber: '9876543210',
    villagePlace: 'Vijayapura'
  };
  const blocked = await callApi('POST', '/api/public/bookings', { body: bookingBody });
  assert.equal(blocked.status, 409);

  const reopened = await callApi('POST', '/api/public/bookings', {
    body: { ...bookingBody, operatingDate: '2026-12-05' }
  });
  assert.equal(reopened.status, 201);
  assert.equal(reopened.json.booking.operatingDate, '2026-12-05');

  const laterWeekday = await callApi('POST', '/api/public/bookings', {
    body: { ...bookingBody, operatingDate: '2026-12-09', idempotencyKey: 'return-date-later-weekday' }
  });
  assert.equal(laterWeekday.status, 409);
  assert.equal(laterWeekday.json.error, 'BOOKING_WINDOW_LIMIT');

  const sundayAfterReturn = await callApi('POST', '/api/public/bookings', {
    body: { ...bookingBody, operatingDate: '2026-12-06', idempotencyKey: 'return-date-sunday' }
  });
  assert.equal(sundayAfterReturn.status, 409);
  assert.equal(sundayAfterReturn.json.error, 'CLINIC_SUNDAY_HOLIDAY');
});

test('A future leave announcement does not block tomorrow and reopens on the declared return date', async () => {
  const { callApi } = setupTestEnv({ testOperatingDate: '2026-12-04' });
  const admin = await callApi('POST', '/api/auth/bootstrap-admin', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      username: 'future_range_admin',
      fullName: 'Future Range Admin',
      password: 'StrongPassword#2026'
    }
  });
  assert.equal(admin.status, 201);

  const unavailable = await callApi('POST', '/api/staff/doctor/availability', {
    token: admin.json.token,
    body: {
      doctorId: 'doc_kulkarni_01',
      startDate: '2026-12-08',
      endDate: '2026-12-10',
      scheduleVisible: false,
      isHolidayOrLeave: true,
      locationStatus: 'OUT_OF_STATION',
      blockedReason: 'Doctor unavailable'
    }
  });
  assert.equal(unavailable.status, 200);

  const returnDate = await callApi('POST', '/api/staff/doctor/availability', {
    token: admin.json.token,
    body: {
      doctorId: 'doc_kulkarni_01',
      startDate: '2026-12-11',
      endDate: '2027-12-11',
      scheduleVisible: true,
      isHolidayOrLeave: false,
      locationStatus: 'IN_TOWN',
      blockedReason: 'Doctor available from this date'
    }
  });
  assert.equal(returnDate.status, 200);

  const tomorrow = await callApi('POST', '/api/public/bookings', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      doctorId: 'doc_kulkarni_01',
      operatingDate: '2026-12-05',
      patientName: 'Tomorrow Patient',
      mobileNumber: '9876543210',
      villagePlace: 'Vijayapura'
    }
  });
  assert.equal(tomorrow.status, 201);
  assert.equal(tomorrow.json.booking.operatingDate, '2026-12-05');

  const publicSchedule = await callApi('GET', '/api/public/hospitals?date=2026-12-05');
  assert.equal(publicSchedule.status, 200);
  assert.equal(
    publicSchedule.json.doctors.find((doctor) => doctor.id === 'doc_kulkarni_01')?.chamberStatus,
    'IN_CHAMBER_ACTIVE'
  );
  assert.ok(publicSchedule.json.availabilityRanges.some((range) =>
    range.doctorId === 'doc_kulkarni_01' &&
    range.operatingDate === '2026-12-08' &&
    range.endDate === '2026-12-10' &&
    !range.scheduleVisible
  ));
  assert.ok(publicSchedule.json.availabilityRanges.some((range) =>
    range.doctorId === 'doc_kulkarni_01' &&
    range.operatingDate === '2026-12-11' &&
    range.scheduleVisible
  ));

  const reset = await callApi('POST', '/api/staff/doctor/availability', {
    token: admin.json.token,
    body: {
      doctorId: 'doc_kulkarni_01',
      startDate: '2026-12-08',
      endDate: '2026-12-10',
      scheduleVisible: true,
      isHolidayOrLeave: false,
      locationStatus: 'IN_TOWN',
      blockedReason: 'Schedule reset by hospital'
    }
  });
  assert.equal(reset.status, 200);
  const resetSchedule = await callApi('GET', '/api/public/hospitals?date=2026-12-09');
  assert.equal(resetSchedule.status, 200);
  assert.ok(resetSchedule.json.availabilityRanges.some((range) =>
    range.doctorId === 'doc_kulkarni_01' &&
    range.operatingDate === '2026-12-08' &&
    range.endDate === '2026-12-10' &&
    range.scheduleVisible &&
    !range.isHolidayOrLeave
  ));
});

test('Public patient queue lookup is rate limited per client IP', async () => {
  const { callApi } = setupTestEnv();
  let last;
  for (let i = 0; i < 21; i += 1) {
    last = await callApi('GET', '/api/public/queue/lookup?hospitalId=hosp_vijayapura_01&query=UNKNOWN' + i + '&date=2026-12-02');
  }
  assert.equal(last.status, 429);
  assert.match(last.json.error, /Too many queue lookup requests/);
});

test('Bootstrap setup secret is accepted only from the dedicated request header', async () => {
  const { callApi } = setupTestEnv();
  const result = await callApi('POST', '/api/auth/bootstrap-admin', {
    bootstrapHeader: false,
    body: {
      hospitalId: 'hosp_vijayapura_01',
      username: 'header_only_admin',
      fullName: 'Header Only Admin',
      password: 'StrongPassword#2026',
      setupSecret: 'test-bootstrap-secret-with-32-characters'
    }
  });
  assert.equal(result.status, 403);
  assert.match(result.json.error, /Invalid bootstrap setup secret/);
});

test('Staff bootstrap, login, logout, password reset, and Hospital A vs Hospital B isolation', async () => {
  const { callApi } = setupTestEnv();

  // Claim Hospital A initial admin
  const claimA = await callApi('POST', '/api/auth/bootstrap-admin', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      username: 'admin_vjp',
      fullName: 'Raghav Admin',
      password: 'StrongPassword#2026'
    }
  });
  assert.equal(claimA.status, 201);
  assert.ok(claimA.json.token);

  // Second claim attempt must fail (409)
  const claimAgain = await callApi('POST', '/api/auth/bootstrap-admin', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      username: 'hacker',
      fullName: 'Hacker',
      password: 'AnotherPassword#123'
    }
  });
  assert.equal(claimAgain.status, 409);

  // Claim Hospital B initial admin
  const claimB = await callApi('POST', '/api/auth/bootstrap-admin', {
    body: {
      hospitalId: 'hosp_indi_02',
      username: 'admin_indi',
      fullName: 'Indi Admin',
      password: 'IndiPassword#2026'
    }
  });
  assert.equal(claimB.status, 201);
  const tokenA = claimA.json.token;
  const tokenB = claimB.json.token;

  // Hospital A admin creates a receptionist
  const createRec = await callApi('POST', '/api/admin/staff', {
    token: tokenA,
    body: {
      username: 'kavita',
      fullName: 'Kavita Desai',
      role: 'RECEPTIONIST',
      password: 'Reception#2026',
      canUpdateDoctorStatus: true,
      canVerifyUpi: true,
      canCloseRegister: true
    }
  });
  assert.equal(createRec.status, 201);

  // Hospital A cannot query Hospital B dashboard
  const crossAccess = await callApi('GET', '/api/staff/dashboard?hospitalId=hosp_indi_02&date=2026-12-01', {
    token: tokenA
  });
  assert.equal(crossAccess.status, 403);

  // Create a booking in Hospital A; Hospital B cannot modify its payment
  const bookA = await callApi('POST', '/api/public/bookings', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      doctorId: 'doc_kulkarni_01',
      operatingDate: '2026-12-01',
      arrivalWindow: 'MORNING_LATE',
      patientName: 'Basavaraj Patil',
      mobileNumber: '9845123401',
      phoneOwner: 'PATIENT_OWN',
      villagePlace: 'Tikota',
      idempotencyKey: 'idem-001'
    }
  });
  assert.equal(bookA.status, 201);
  const apptIdA = bookA.json.booking.id;

  const crossMutate = await callApi('POST', `/api/staff/payments/${apptIdA}`, {
    token: tokenB,
    body: { action: 'COLLECT_CASH' }
  });
  assert.equal(crossMutate.status, 404);

  // Password reset-code endpoints are intentionally removed.
  const resetReq = await callApi('POST', '/api/auth/request-reset', {
    token: tokenA,
    body: { username: 'kavita' }
  });
  assert.equal(resetReq.status, 404);

  // Existing username/password login remains valid.
  const goodLogin = await callApi('POST', '/api/auth/login', {
    body: { hospitalId: 'hosp_vijayapura_01', username: 'kavita', password: 'Reception#2026' }
  });
  assert.equal(goodLogin.status, 200);

  // Logout revokes token
  await callApi('POST', '/api/auth/logout', { token: goodLogin.json.token });
  const afterLogout = await callApi('GET', '/api/staff/dashboard?date=2026-12-01', {
    token: goodLogin.json.token
  });
  assert.equal(afterLogout.status, 401);
});

test('Family shared mobile, walk-in single queue, emergency priority, schedule visibility OFF, UPI pending->verified, QR safety', async () => {
  const { callApi } = setupTestEnv();
  const claim = await callApi('POST', '/api/auth/bootstrap-admin', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      username: 'admin_vjp',
      fullName: 'Dr Kulkarni Admin',
      password: 'StrongPassword#2026'
    }
  });
  const token = claim.json.token;

  // Two different family members sharing the exact same mobile number
  const fam1 = await callApi('POST', '/api/public/bookings', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      doctorId: 'doc_kulkarni_01',
      operatingDate: '2026-12-01',
      arrivalWindow: 'MORNING_EARLY',
      patientName: 'Lakshmi Bai',
      mobileNumber: '9741088212',
      phoneOwner: 'FAMILY_MEMBER',
      villagePlace: 'Bableshwar',
      payTokenNowViaUpi: true,
      idempotencyKey: 'fam-1'
    }
  });
  assert.equal(fam1.status, 201);
  assert.equal(fam1.json.booking.queueNumber, 1);
  assert.equal(fam1.json.booking.verificationState, 'PENDING');

  // Idempotent retry returns same queue number without duplicating
  const fam1Retry = await callApi('POST', '/api/public/bookings', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      doctorId: 'doc_kulkarni_01',
      operatingDate: '2026-12-01',
      arrivalWindow: 'MORNING_EARLY',
      patientName: 'Lakshmi Bai',
      mobileNumber: '9741088212',
      phoneOwner: 'FAMILY_MEMBER',
      villagePlace: 'Bableshwar',
      payTokenNowViaUpi: true,
      idempotencyKey: 'fam-1'
    }
  });
  assert.equal(fam1Retry.status, 200);
  assert.equal(fam1Retry.json.duplicate, true);
  assert.equal(fam1Retry.json.booking.queueNumber, 1);

  const fam2 = await callApi('POST', '/api/public/bookings', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      doctorId: 'doc_kulkarni_01',
      operatingDate: '2026-12-01',
      arrivalWindow: 'MORNING_LATE',
      patientName: 'Rameshwarappa Goudar',
      mobileNumber: '9741088212',
      phoneOwner: 'FAMILY_MEMBER',
      villagePlace: 'Bableshwar',
      idempotencyKey: 'fam-2'
    }
  });
  assert.equal(fam2.status, 201);
  assert.equal(fam2.json.booking.queueNumber, 2);

  // Walk-in joins exact same sequential queue -> Queue #3
  const walkIn = await callApi('POST', '/api/staff/bookings', {
    token,
    body: {
      hospitalId: 'hosp_vijayapura_01',
      doctorId: 'doc_kulkarni_01',
      operatingDate: '2026-12-01',
      arrivalWindow: 'MORNING_LATE',
      patientName: 'Siddappa Walkin',
      mobileNumber: '9900231145',
      phoneOwner: 'PATIENT_OWN',
      villagePlace: 'Vijayapura',
      bookingType: 'WALK_IN'
    }
  });
  assert.equal(walkIn.status, 201);
  assert.equal(walkIn.json.booking.queueNumber, 3);
  assert.equal(walkIn.json.booking.bookingType, 'WALK_IN');

  // QR verification does NOT expose full mobile number
  const qrRes = await callApi('GET', `/api/public/qr/verify?token=${fam1.json.booking.qrVerificationToken}`);
  assert.equal(qrRes.status, 200);
  assert.equal(qrRes.json.bookingRef, fam1.json.booking.bookingRef);
  assert.equal(qrRes.json.mobileNumber, undefined);

  // Typing a UPI transaction ref keeps payment PENDING until staff verifies account
  const submitRef = await callApi('POST', `/api/staff/payments/${fam1.json.booking.id}`, {
    token,
    body: { action: 'SUBMIT_UPI_REF', transactionRef: 'UTR99887766' }
  });
  assert.equal(submitRef.json.payment.verificationState, 'PENDING');

  const verifyUpi = await callApi('POST', `/api/staff/payments/${fam1.json.booking.id}`, {
    token,
    body: { action: 'VERIFY_UPI', transactionRef: 'UTR99887766', note: 'Verified in clinic SBI app' }
  });
  assert.equal(verifyUpi.json.payment.verificationState, 'VERIFIED');

  // Emergency priority shifts walk-in ETA
  const emergencyRes = await callApi('POST', `/api/staff/queue/${walkIn.json.booking.id}/status`, {
    token,
    body: { action: 'TOGGLE_EMERGENCY' }
  });
  assert.equal(emergencyRes.status, 200);

  // Schedule visibility OFF prevents new public bookings while preserving existing confirmed bookings
  const hideSchedule = await callApi('POST', '/api/staff/doctor/availability', {
    token,
    body: {
      doctorId: 'doc_kulkarni_01',
      startDate: '2026-12-01',
      endDate: '2026-12-01',
      scheduleVisible: false,
      blockedReason: 'Doctor attending emergency surgery'
    }
  });
  assert.equal(hideSchedule.status, 200);

  const blockedPublic = await callApi('POST', '/api/public/bookings', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      doctorId: 'doc_kulkarni_01',
      operatingDate: '2026-12-01',
      arrivalWindow: 'EVENING_EARLY',
      patientName: 'Late Patient',
      mobileNumber: '9911223344',
      phoneOwner: 'PATIENT_OWN',
      villagePlace: 'Indi'
    }
  });
  assert.equal(blockedPublic.status, 409);
  assert.equal(blockedPublic.json.error, 'SCHEDULE_VISIBILITY_OFF');

  const dashAfter = await callApi('GET', '/api/staff/dashboard?date=2026-12-01', { token });
  assert.equal(dashAfter.json.appointments.length, 3);
});

test('Per-hospital Google Drive OAuth, hierarchical upload, network failure pending-retry, and idempotent register close', async () => {
  let failDriveNetwork = true;
  const uploadedPayloads = [];

  const mockGoogleFetch = async (url, init = {}) => {
    const strUrl = String(url);
    if (strUrl.includes('oauth2.googleapis.com/token') && String(init.body).includes('authorization_code')) {
      return new Response(JSON.stringify({ access_token: 'acc_123', refresh_token: 'ref_hosp_a' }), { status: 200 });
    }
    if (strUrl.includes('oauth2.googleapis.com/userinfo')) {
      return new Response(JSON.stringify({ email: 'siddheshwara.records@gmail.com' }), { status: 200 });
    }
    if (strUrl.includes('oauth2.googleapis.com/token') && String(init.body).includes('refresh_token')) {
      if (failDriveNetwork) throw new Error('Network unreachable');
      return new Response(JSON.stringify({ access_token: 'acc_refreshed' }), { status: 200 });
    }
    if (strUrl.includes('drive/v3/files') && (!init.method || init.method === 'GET')) {
      return new Response(JSON.stringify({ files: [] }), { status: 200 });
    }
    if (strUrl.includes('upload/drive/v3/files')) {
      uploadedPayloads.push(String(init.body));
      return new Response(JSON.stringify({ id: 'drive_file_001' }), { status: 200 });
    }
    if (strUrl.includes('drive/v3/files') && init.method === 'POST') {
      const parsed = JSON.parse(init.body);
      return new Response(JSON.stringify({ id: `folder_${parsed.name}` }), { status: 200 });
    }
    return new Response('{}', { status: 200 });
  };

  const { callApi } = setupTestEnv({ fetchImpl: mockGoogleFetch });
  const claim = await callApi('POST', '/api/auth/bootstrap-admin', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      username: 'admin_vjp',
      fullName: 'Admin User',
      password: 'StrongPassword#2026'
    }
  });
  const token = claim.json.token;

  // Connect Hospital A's own Google Drive via OAuth state + callback
  const connectRes = await callApi('GET', '/api/admin/drive/connect-url', { token });
  assert.equal(connectRes.status, 200);
  assert.equal(connectRes.json.configured, true);
  const authUrl = new URL(connectRes.json.authUrl);
  assert.ok(authUrl.searchParams.get('scope').includes('drive.file'));
  const state = authUrl.searchParams.get('state');

  const cbRes = await callApi('GET', `/api/oauth/google-drive/callback?code=auth_code_abc&state=${encodeURIComponent(state)}`);
  assert.equal(cbRes.status, 200);

  // Create booking & collect cash
  const book = await callApi('POST', '/api/public/bookings', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      doctorId: 'doc_kulkarni_01',
      operatingDate: '2026-12-01',
      arrivalWindow: 'MORNING_EARLY',
      patientName: 'Anand Kulkarni',
      mobileNumber: '9845998877',
      phoneOwner: 'PATIENT_OWN',
      villagePlace: 'Vijayapura'
    }
  });
  await callApi('POST', `/api/staff/payments/${book.json.booking.id}`, {
    token,
    body: { action: 'COLLECT_CASH' }
  });

  // Close register while Drive network fails -> must save register, reset queue, and mark PENDING_RETRY (never falsely UPLOADED)
  const closeOffline = await callApi('POST', '/api/staff/register/close', {
    token,
    body: {
      doctorId: 'doc_kulkarni_01',
      operatingDate: '2026-12-01',
      idempotencyKey: 'close-2026-12-01',
      pdfBase64: 'JVBERi0xLjQK',
      confirmStartFresh: true
    }
  });
  assert.equal(closeOffline.status, 200);
  assert.equal(closeOffline.json.driveBackupStatus, 'PENDING_RETRY');
  assert.equal(closeOffline.json.queueReset, true);

  // Idempotent repeat close returns alreadyClosed without duplicating
  const closeRepeat = await callApi('POST', '/api/staff/register/close', {
    token,
    body: {
      doctorId: 'doc_kulkarni_01',
      operatingDate: '2026-12-01',
      idempotencyKey: 'close-2026-12-01',
      confirmStartFresh: true
    }
  });
  assert.equal(closeRepeat.status, 200);
  assert.equal(closeRepeat.json.alreadyClosed, true);

  // Network returns -> retry upload succeeds to DOCTOR APPOINTMENTS / Sri Siddheshwara Clinic / 2026 / 12 / Daily Register PDFs
  failDriveNetwork = false;
  const retryRes = await callApi('POST', '/api/admin/drive/upload-register', {
    token,
    body: {
      registerId: closeOffline.json.registerId,
      pdfBase64: 'JVBERi0xLjQK'
    }
  });
  assert.equal(retryRes.status, 200);
  assert.equal(retryRes.json.uploaded, true);
  assert.equal(retryRes.json.filename, '2026-12-01_Daily_Register_Sri_Siddheshwara_Clinic.pdf');
  assert.equal(retryRes.json.folderPath, 'DOCTOR APPOINTMENTS / Sri Siddheshwara Clinic / 2026 / 12 / Daily Register PDFs');
  assert.equal(uploadedPayloads.length, 1);

  // Usage metrics endpoint reports healthy D1 row counts
  const usageRes = await callApi('GET', '/api/admin/usage', { token });
  assert.equal(usageRes.status, 200);
  assert.equal(usageRes.json.activeQueueCount, 0);
  assert.equal(usageRes.json.savedRegistersCount, 1);
});


test('Administrator bootstrap is closed when its one-time setup secret is not configured', async () => {
  const { callApi } = setupTestEnv({ withBootstrapSecret: false });
  const claim = await callApi('POST', '/api/auth/bootstrap-admin', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      username: 'admin_vjp',
      fullName: 'Clinic Admin',
      password: 'StrongPassword#2026'
    }
  });
  assert.equal(claim.status, 503);
  assert.match(claim.json.error, /BOOTSTRAP_SETUP_SECRET/);
});

test('Consultation timer, active consultation lock, next-3 Kannada alerts, deduplication, and staff queue timing update', async () => {
  const { callApi } = setupTestEnv();
  const claim = await callApi('POST', '/api/auth/bootstrap-admin', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      username: 'dr_kulkarni',
      fullName: 'Dr. Kulkarni',
      password: 'StrongPassword#2026'
    }
  });
  assert.equal(claim.status, 201);
  const token = claim.json.token;

  // Create 6 patients in queue (patient time-slot input ignored; hospital issues session/timing)
  const bookings = [];
  for (let i = 1; i <= 6; i += 1) {
    const res = await callApi('POST', '/api/public/bookings', {
      body: {
        hospitalId: 'hosp_vijayapura_01',
        doctorId: 'doc_kulkarni_01',
        operatingDate: '2026-12-01',
        arrivalWindow: 'EVENING_LATE',
        patientName: `Patient ${i}`,
        mobileNumber: `984500000${i}`,
        phoneOwner: 'PATIENT_OWN',
        villagePlace: 'Vijayapura',
        idempotencyKey: `timer-alert-${i}`
      }
    });
    assert.equal(res.status, 201);
    assert.ok(res.json.booking.sessionName.startsWith('Morning OPD'));
    assert.equal(res.json.booking.consultStartedAt, null);
    bookings.push(res.json.booking);
  }

  // Starting Q1 starts timer and sends alerts strictly to Q2, Q3, Q4 (next 3 eligible waiting patients)
  const startQ1 = await callApi('POST', `/api/staff/queue/${bookings[0].id}/status`, {
    token,
    body: { action: 'START_CONSULTATION' }
  });
  assert.equal(startQ1.status, 200);
  assert.ok(startQ1.json.consultStartedAt);
  assert.equal(startQ1.json.alertedPatients.length, 3);
  assert.deepEqual(
    startQ1.json.alertedPatients.map((a) => a.queueNumber),
    [2, 3, 4]
  );
  assert.equal(
    startQ1.json.alertedPatients[0].messageText,
    'ನಿಮ್ಮ ಸರದಿ ಬರಲಿದೆ, ಸಿದ್ಧರಾಗಿ ಇರಿ. ದಯವಿಟ್ಟು ವೈದ್ಯರ ಕೊಠಡಿಯ ಹತ್ತಿರ ಕಾಯಿರಿ.'
  );

  // Starting Q2 while Q1 is active MUST be blocked (no simultaneous consultations)
  const doubleStart = await callApi('POST', `/api/staff/queue/${bookings[1].id}/status`, {
    token,
    body: { action: 'START_CONSULTATION' }
  });
  assert.equal(doubleStart.status, 409);
  assert.equal(doubleStart.json.error, 'ACTIVE_CONSULTATION_EXISTS');

  // Re-triggering START_CONSULTATION on Q1 must NOT duplicate alerts for Q2, Q3, Q4
  const repeatStartQ1 = await callApi('POST', `/api/staff/queue/${bookings[0].id}/status`, {
    token,
    body: { action: 'START_CONSULTATION' }
  });
  assert.equal(repeatStartQ1.status, 200);
  assert.equal(repeatStartQ1.json.alertedPatients.length, 0);

  // Marking Q3 absent promotes Q5 into top 3 and alerts Q5 immediately without re-alerting Q2/Q4
  const absentQ3 = await callApi('POST', `/api/staff/queue/${bookings[2].id}/status`, {
    token,
    body: { action: 'MARK_ABSENT' }
  });
  assert.equal(absentQ3.status, 200);
  assert.deepEqual(
    absentQ3.json.alertedPatients.map((a) => a.queueNumber),
    [5]
  );

  // Public queue lookup returns active alert & Kannada voice message, then ack marks DELIVERED
  const lookupQ2 = await callApi(
    'GET',
    `/api/public/queue/lookup?hospitalId=hosp_vijayapura_01&query=${encodeURIComponent(bookings[1].bookingRef)}&date=2026-12-01`
  );
  assert.equal(lookupQ2.status, 200);
  assert.equal(lookupQ2.json.results[0].activeAlert, true);
  assert.equal(lookupQ2.json.results[0].alertStatus, 'SENT');
  assert.equal(
    lookupQ2.json.results[0].kannadaVoiceMessage,
    'ನಿಮ್ಮ ಸರದಿ ಬರಲಿದೆ, ಸಿದ್ಧರಾಗಿ ಇರಿ. ದಯವಿಟ್ಟು ವೈದ್ಯರ ಕೊಠಡಿಯ ಹತ್ತಿರ ಕಾಯಿರಿ.'
  );

  const ackQ2 = await callApi('POST', '/api/public/alerts/ack', {
    body: {
      hospitalId: 'hosp_vijayapura_01',
      bookingRef: bookings[1].bookingRef,
      turnKey: lookupQ2.json.results[0].alertTurnKey
    }
  });
  assert.equal(ackQ2.status, 200);
  assert.equal(ackQ2.json.alertStatus, 'DELIVERED');

  // Complete Q1 records consultEndedAt and actualDurationSeconds
  const completeQ1 = await callApi('POST', `/api/staff/queue/${bookings[0].id}/status`, {
    token,
    body: { action: 'COMPLETE_CONSULTATION' }
  });
  assert.equal(completeQ1.status, 200);
  assert.ok(completeQ1.json.consultEndedAt);
  assert.equal(typeof completeQ1.json.actualDurationSeconds, 'number');

  // Staff can modify hospital-issued timing & swap queue number for Q6 -> Q2
  const editTiming = await callApi('POST', `/api/staff/queue/${bookings[5].id}/timing`, {
    token,
    body: {
      queueNumber: 2,
      issuedTimingLabel: '10:15 AM (Hospital Issued)'
    }
  });
  assert.equal(editTiming.status, 200);
  assert.equal(editTiming.json.booking.queueNumber, 2);
  assert.equal(editTiming.json.booking.issuedTimingLabel, '10:15 AM (Hospital Issued)');
});


test('Two independent hospital Workers use separate Google OAuth clients and Drive token stores', async () => {
  const oauthRequests = [];
  const isolatedGoogleFetch = async (url, init = {}) => {
    const target = String(url);
    if (target.includes('oauth2.googleapis.com/token') && String(init.body).includes('authorization_code')) {
      const params = new URLSearchParams(String(init.body));
      oauthRequests.push({
        clientId: params.get('client_id'),
        redirectUri: params.get('redirect_uri')
      });
      const suffix = params.get('client_id').split('.')[0];
      return new Response(JSON.stringify({
        access_token: `access_${suffix}`,
        refresh_token: `refresh_${suffix}`
      }), { status: 200 });
    }
    if (target.includes('googleapis.com/oauth2/v2/userinfo')) {
      const access = String(init.headers?.Authorization || '').replace('Bearer ', '');
      return new Response(JSON.stringify({ email: `${access}@hospital-drive.test` }), { status: 200 });
    }
    if (target.includes('oauth2.googleapis.com/token') && String(init.body).includes('refresh_token')) {
      return new Response(JSON.stringify({ access_token: 'refreshed_access' }), { status: 200 });
    }
    if (target.includes('drive/v3/files') && (!init.method || init.method === 'GET')) {
      return new Response(JSON.stringify({ files: [] }), { status: 200 });
    }
    if (target.includes('drive/v3/files') && init.method === 'POST') {
      const folder = JSON.parse(String(init.body));
      return new Response(JSON.stringify({ id: `folder_${folder.name}` }), { status: 200 });
    }
    return new Response('{}', { status: 200 });
  };

  const hospitalA = setupTestEnv({ fetchImpl: isolatedGoogleFetch });
  const hospitalB = setupTestEnv({ fetchImpl: isolatedGoogleFetch });

  // Each deployed Worker has its own environment and its own D1 binding.
  Object.assign(hospitalA.env, {
    GOOGLE_OAUTH_CLIENT_ID: 'hospital-a.apps.googleusercontent.com',
    GOOGLE_OAUTH_CLIENT_SECRET: 'hospital-a-client-secret',
    GOOGLE_OAUTH_REDIRECT_URI: 'https://hospital-a-api.test/api/oauth/google-drive/callback',
    SESSION_SIGNING_SECRET: 'hospital-a-session-signing-secret-32-bytes',
    DRIVE_TOKEN_ENCRYPTION_KEY: 'hospital-a-drive-encryption-key-32bytes'
  });
  Object.assign(hospitalB.env, {
    GOOGLE_OAUTH_CLIENT_ID: 'hospital-b.apps.googleusercontent.com',
    GOOGLE_OAUTH_CLIENT_SECRET: 'hospital-b-client-secret',
    GOOGLE_OAUTH_REDIRECT_URI: 'https://hospital-b-api.test/api/oauth/google-drive/callback',
    SESSION_SIGNING_SECRET: 'hospital-b-session-signing-secret-32-bytes',
    DRIVE_TOKEN_ENCRYPTION_KEY: 'hospital-b-drive-encryption-key-32bytes'
  });

  async function connectOwnDrive(env, label) {
    const claim = await env.callApi('POST', '/api/auth/bootstrap-admin', {
      body: {
        hospitalId: 'hosp_vijayapura_01',
        username: `admin_${label}`,
        fullName: `Admin ${label}`,
        password: 'StrongPassword#2026'
      }
    });
    assert.equal(claim.status, 201);

    const connect = await env.callApi('GET', '/api/admin/drive/connect-url', { token: claim.json.token });
    assert.equal(connect.status, 200);
    assert.equal(connect.json.configured, true);
    const authUrl = new URL(connect.json.authUrl);
    const state = authUrl.searchParams.get('state');
    assert.ok(state);

    const callback = await env.callApi(
      'GET',
      `/api/oauth/google-drive/callback?code=auth_code_${label}&state=${encodeURIComponent(state)}`
    );
    assert.equal(callback.status, 200);
    return env.sqlite.prepare(
      'SELECT google_email, encrypted_refresh_token FROM hospital_drive_connections WHERE hospital_id = ?'
    ).get('hosp_vijayapura_01');
  }

  const driveA = await connectOwnDrive(hospitalA, 'a');
  const driveB = await connectOwnDrive(hospitalB, 'b');

  assert.equal(driveA.google_email, 'access_hospital-a@hospital-drive.test');
  assert.equal(driveB.google_email, 'access_hospital-b@hospital-drive.test');
  assert.notEqual(driveA.encrypted_refresh_token, driveB.encrypted_refresh_token);
  assert.deepEqual(
    oauthRequests.map((request) => request.clientId).sort(),
    ['hospital-a.apps.googleusercontent.com', 'hospital-b.apps.googleusercontent.com']
  );
  assert.deepEqual(
    oauthRequests.map((request) => request.redirectUri).sort(),
    [
      'https://hospital-a-api.test/api/oauth/google-drive/callback',
      'https://hospital-b-api.test/api/oauth/google-drive/callback'
    ]
  );

  // A signed OAuth state from one Worker must not be accepted by the other Worker.
  const connectA = await hospitalA.callApi('GET', '/api/admin/drive/connect-url', {
    token: (await hospitalA.callApi('POST', '/api/auth/login', {
      body: {
        hospitalId: 'hosp_vijayapura_01',
        username: 'admin_a',
        password: 'StrongPassword#2026'
      }
    })).json.token
  });
  const stateFromA = new URL(connectA.json.authUrl).searchParams.get('state');
  const crossWorkerCallback = await hospitalB.callApi(
    'GET',
    `/api/oauth/google-drive/callback?code=cross_worker_code&state=${encodeURIComponent(stateFromA)}`
  );
  assert.equal(crossWorkerCallback.status, 400);
});


test('Licensed clinic receives a server-created 90-day trial after registration', async () => {
  const { callApi, licenseRecords } = setupTestEnv({ seedClinics: false });
  const issued = await callApi('POST', '/api/owner/registration-codes', { body: { expiresInDays: 7 } });
  const registered = await callApi('POST', '/api/auth/register-clinic', {
    body: {
      code: issued.json.code,
      clinicName: 'Trial Clinic',
      branchPlace: 'Vijayapura',
      contactNumber: '+91 9876543210',
      username: 'trial_admin',
      fullName: 'Dr Trial',
      password: 'TrialPassword#2026'
    }
  });
  assert.equal(registered.status, 201);
  assert.equal(registered.json.license.status, 'TRIAL');
  assert.equal(registered.json.license.daysRemaining, 90);
  assert.ok(licenseRecords.has(registered.json.clinic.id));
});

test('Temporary central licensing outage keeps new clinic pending and fails closed without blocking registration', async () => {
  const { callApi, licenseRecords } = setupTestEnv({ seedClinics: false, licensingUnavailable: true });
  const issued = await callApi('POST', '/api/owner/registration-codes', { body: { expiresInDays: 7 } });
  const registered = await callApi('POST', '/api/auth/register-clinic', {
    body: {
      code: issued.json.code,
      clinicName: 'Pending Trial Clinic',
      branchPlace: 'Vijayapura',
      contactNumber: '+91 9876543210',
      username: 'pending_admin',
      fullName: 'Dr Pending',
      password: 'TrialPassword#2026'
    }
  });

  assert.equal(registered.status, 201);
  assert.equal(registered.json.license, null);
  assert.equal(registered.json.licensePending, true);
  assert.equal(licenseRecords.size, 0);

  const blockedBooking = await callApi('POST', '/api/public/bookings', {
    body: { hospitalId: registered.json.clinic.id }
  });
  assert.equal(blockedBooking.status, 503);
  assert.equal(blockedBooking.json.error, 'LICENSING_SERVICE_UNAVAILABLE');

  const readableDashboard = await callApi('GET', '/api/staff/dashboard?date=2026-12-01', {
    token: registered.json.token
  });
  assert.equal(readableDashboard.status, 200);
});

test('Expired licence blocks new bookings and staff changes but leaves dashboard readable', async () => {
  const { callApi, licenseRecords } = setupTestEnv({ seedClinics: false });
  const issued = await callApi('POST', '/api/owner/registration-codes', { body: { expiresInDays: 7 } });
  const registered = await callApi('POST', '/api/auth/register-clinic', {
    body: {
      code: issued.json.code,
      clinicName: 'Expired Trial Clinic',
      branchPlace: 'Vijayapura',
      contactNumber: '+91 9876543210',
      username: 'expired_admin',
      fullName: 'Dr Expired',
      password: 'TrialPassword#2026'
    }
  });
  const clinicId = registered.json.clinic.id;
  licenseRecords.get(clinicId).expiresAt = new Date(Date.now() - 1000).toISOString();

  const blockedBooking = await callApi('POST', '/api/public/bookings', {
    body: { hospitalId: clinicId }
  });
  assert.equal(blockedBooking.status, 402);
  assert.equal(blockedBooking.json.error, 'LICENSE_EXPIRED');

  const blockedChange = await callApi('POST', '/api/staff/doctor/status', {
    token: registered.json.token,
    body: {}
  });
  assert.equal(blockedChange.status, 402);
  assert.equal(blockedChange.json.error, 'LICENSE_EXPIRED');

  const readableDashboard = await callApi('GET', '/api/staff/dashboard?date=2026-12-01', {
    token: registered.json.token
  });
  assert.equal(readableDashboard.status, 200);
});


test('Authenticated clinic licence status endpoint returns server-authoritative trial details', async () => {
  const { callApi } = setupTestEnv({ seedClinics: false });
  const issued = await callApi('POST', '/api/owner/registration-codes', { body: { expiresInDays: 7 } });
  const registered = await callApi('POST', '/api/auth/register-clinic', {
    body: {
      code: issued.json.code,
      clinicName: 'Status Clinic',
      branchPlace: 'Vijayapura',
      contactNumber: '+91 9876543210',
      username: 'status_admin',
      fullName: 'Dr Status',
      password: 'TrialPassword#2026'
    }
  });
  const status = await callApi('GET', '/api/license/status', { token: registered.json.token });
  assert.equal(status.status, 200);
  assert.equal(status.json.license.status, 'TRIAL');
  assert.equal(status.json.license.daysRemaining, 90);
});
