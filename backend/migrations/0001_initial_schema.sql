-- DOCTOR VISIT — Stage 2 Multi-Hospital Relational Schema (Cloudflare D1 / SQLite)
-- Developed by SVANAM SOFTS (www.svanamsofts.com - Vijayapura)
-- Monetary values stored in integer minor units (paise: 100 paise = ₹1).

PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS hospitals (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    branch_place TEXT NOT NULL,
    address TEXT NOT NULL,
    contact_number TEXT NOT NULL,
    booking_link TEXT NOT NULL UNIQUE,
    qr_payload TEXT NOT NULL,
    upi_id TEXT NOT NULL,
    upi_recipient_name TEXT NOT NULL,
    consultation_fee_paise INTEGER NOT NULL CHECK (consultation_fee_paise >= 0),
    default_token_advance_paise INTEGER NOT NULL CHECK (default_token_advance_paise >= 0),
    active_session_name TEXT NOT NULL,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS hospital_branches (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    branch_name TEXT NOT NULL,
    place TEXT NOT NULL,
    address TEXT NOT NULL,
    contact_number TEXT NOT NULL,
    is_primary INTEGER NOT NULL DEFAULT 1,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_branches_hospital ON hospital_branches(hospital_id);

CREATE TABLE IF NOT EXISTS doctors (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    speciality TEXT NOT NULL,
    qualification TEXT NOT NULL,
    registration_number TEXT NOT NULL,
    published_contact_number TEXT NOT NULL DEFAULT '',
    publish_contact_to_patients INTEGER NOT NULL DEFAULT 0,
    avg_consult_minutes INTEGER NOT NULL DEFAULT 12,
    active INTEGER NOT NULL DEFAULT 1,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_doctors_hospital ON doctors(hospital_id);

CREATE TABLE IF NOT EXISTS doctor_locations (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    doctor_id TEXT NOT NULL REFERENCES doctors(id) ON DELETE CASCADE,
    location_name TEXT NOT NULL,
    address TEXT NOT NULL,
    is_default INTEGER NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS idx_doc_locations_hosp ON doctor_locations(hospital_id, doctor_id);

CREATE TABLE IF NOT EXISTS doctor_schedules (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    doctor_id TEXT NOT NULL REFERENCES doctors(id) ON DELETE CASCADE,
    day_of_week INTEGER NOT NULL CHECK (day_of_week BETWEEN 0 AND 6),
    session_name TEXT NOT NULL,
    start_minutes INTEGER NOT NULL,
    end_minutes INTEGER NOT NULL,
    extended_minutes INTEGER NOT NULL DEFAULT 0,
    active INTEGER NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS idx_doc_schedules_hosp ON doctor_schedules(hospital_id, doctor_id);

CREATE TABLE IF NOT EXISTS doctor_availability (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    doctor_id TEXT NOT NULL REFERENCES doctors(id) ON DELETE CASCADE,
    operating_date TEXT NOT NULL,
    end_date TEXT NOT NULL,
    location_status TEXT NOT NULL DEFAULT 'IN_TOWN'
        CHECK (location_status IN ('IN_TOWN', 'OUT_OF_STATION', 'NOT_CONFIRMED')),
    chamber_status TEXT NOT NULL DEFAULT 'IN_CHAMBER_ACTIVE'
        CHECK (chamber_status IN ('IN_CHAMBER_ACTIVE', 'PAUSED_NOT_IN_CHAMBER', 'DELAYED')),
    schedule_visible INTEGER NOT NULL DEFAULT 1,
    is_holiday_or_leave INTEGER NOT NULL DEFAULT 0,
    break_active INTEGER NOT NULL DEFAULT 0,
    break_minutes INTEGER NOT NULL DEFAULT 0,
    delay_minutes INTEGER NOT NULL DEFAULT 0,
    blocked_reason TEXT NOT NULL DEFAULT '',
    updated_by_staff_id TEXT,
    updated_at TEXT NOT NULL,
    UNIQUE(hospital_id, doctor_id, operating_date, end_date)
);
CREATE INDEX IF NOT EXISTS idx_doc_avail_lookup ON doctor_availability(hospital_id, doctor_id, operating_date, end_date);

CREATE TABLE IF NOT EXISTS staff_roles (
    role_code TEXT PRIMARY KEY,
    display_name TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS staff_users (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    username TEXT NOT NULL,
    full_name TEXT NOT NULL,
    role_code TEXT NOT NULL REFERENCES staff_roles(role_code),
    password_hash TEXT NOT NULL,
    password_salt TEXT NOT NULL,
    password_reset_token_hash TEXT,
    password_reset_expires_at TEXT,
    active INTEGER NOT NULL DEFAULT 1,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    UNIQUE(hospital_id, username)
);
CREATE INDEX IF NOT EXISTS idx_staff_hospital ON staff_users(hospital_id, active);

CREATE TABLE IF NOT EXISTS staff_permissions (
    staff_user_id TEXT PRIMARY KEY REFERENCES staff_users(id) ON DELETE CASCADE,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    can_update_doctor_status INTEGER NOT NULL DEFAULT 0,
    can_verify_upi INTEGER NOT NULL DEFAULT 0,
    can_close_register INTEGER NOT NULL DEFAULT 0,
    can_manage_staff INTEGER NOT NULL DEFAULT 0,
    can_manage_drive INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_staff_perm_hosp ON staff_permissions(hospital_id);

CREATE TABLE IF NOT EXISTS staff_sessions (
    id TEXT PRIMARY KEY,
    token_hash TEXT NOT NULL UNIQUE,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    staff_user_id TEXT NOT NULL REFERENCES staff_users(id) ON DELETE CASCADE,
    role_code TEXT NOT NULL,
    expires_at TEXT NOT NULL,
    revoked_at TEXT,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_sessions_token ON staff_sessions(token_hash);
CREATE INDEX IF NOT EXISTS idx_sessions_hosp ON staff_sessions(hospital_id, staff_user_id);

CREATE TABLE IF NOT EXISTS patients (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    full_name TEXT NOT NULL,
    mobile_number TEXT NOT NULL,
    phone_owner TEXT NOT NULL CHECK (phone_owner IN ('PATIENT_OWN', 'FAMILY_MEMBER')),
    village_place TEXT NOT NULL,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_patients_mobile ON patients(hospital_id, mobile_number);

CREATE TABLE IF NOT EXISTS appointments (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    doctor_id TEXT NOT NULL REFERENCES doctors(id) ON DELETE CASCADE,
    patient_id TEXT NOT NULL REFERENCES patients(id) ON DELETE CASCADE,
    booking_ref TEXT NOT NULL UNIQUE,
    qr_verification_token TEXT NOT NULL UNIQUE,
    idempotency_key TEXT,
    operating_date TEXT NOT NULL,
    arrival_window TEXT NOT NULL,
    booking_type TEXT NOT NULL CHECK (booking_type IN ('ONLINE_PATIENT', 'WALK_IN', 'RECEPTION_BOOKING')),
    notes TEXT NOT NULL DEFAULT '',
    created_by_staff_id TEXT,
    created_at TEXT NOT NULL,
    UNIQUE(hospital_id, idempotency_key)
);
CREATE INDEX IF NOT EXISTS idx_appts_hosp_date ON appointments(hospital_id, operating_date);
CREATE INDEX IF NOT EXISTS idx_appts_ref ON appointments(booking_ref);

CREATE TABLE IF NOT EXISTS queue_entries (
    id TEXT PRIMARY KEY,
    appointment_id TEXT NOT NULL UNIQUE REFERENCES appointments(id) ON DELETE CASCADE,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    doctor_id TEXT NOT NULL REFERENCES doctors(id) ON DELETE CASCADE,
    operating_date TEXT NOT NULL,
    queue_number INTEGER NOT NULL,
    status TEXT NOT NULL DEFAULT 'WAITING'
        CHECK (status IN ('WAITING', 'IN_CONSULTATION', 'PAUSED', 'COMPLETED', 'CANCELLED', 'ABSENT')),
    is_emergency_priority INTEGER NOT NULL DEFAULT 0,
    estimated_consult_minutes INTEGER NOT NULL,
    updated_at TEXT NOT NULL,
    UNIQUE(hospital_id, doctor_id, operating_date, queue_number)
);
CREATE INDEX IF NOT EXISTS idx_queue_active ON queue_entries(hospital_id, doctor_id, operating_date, status);

CREATE TABLE IF NOT EXISTS payment_records (
    id TEXT PRIMARY KEY,
    appointment_id TEXT NOT NULL UNIQUE REFERENCES appointments(id) ON DELETE CASCADE,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    fee_paise INTEGER NOT NULL,
    advance_paise INTEGER NOT NULL DEFAULT 0,
    collected_paise INTEGER NOT NULL DEFAULT 0,
    balance_due_paise INTEGER NOT NULL DEFAULT 0,
    payment_mode TEXT NOT NULL DEFAULT 'UNPAID' CHECK (payment_mode IN ('CASH', 'UPI', 'OTHER', 'UNPAID')),
    transaction_ref TEXT NOT NULL DEFAULT '',
    verification_state TEXT NOT NULL DEFAULT 'PENDING'
        CHECK (verification_state IN ('PENDING', 'VERIFIED', 'COLLECTED', 'BALANCE_DUE', 'REFUNDED')),
    updated_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_payments_hosp ON payment_records(hospital_id, verification_state);

CREATE TABLE IF NOT EXISTS payment_verifications (
    id TEXT PRIMARY KEY,
    payment_record_id TEXT NOT NULL REFERENCES payment_records(id) ON DELETE CASCADE,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    verified_by_staff_id TEXT NOT NULL REFERENCES staff_users(id),
    verified_by_name TEXT NOT NULL,
    previous_state TEXT NOT NULL,
    new_state TEXT NOT NULL,
    transaction_ref TEXT NOT NULL DEFAULT '',
    verification_note TEXT NOT NULL DEFAULT '',
    verified_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_pay_verif_hosp ON payment_verifications(hospital_id, verified_at);

CREATE TABLE IF NOT EXISTS daily_registers (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    doctor_id TEXT NOT NULL REFERENCES doctors(id) ON DELETE CASCADE,
    operating_date TEXT NOT NULL,
    total_bookings INTEGER NOT NULL,
    completed_count INTEGER NOT NULL,
    waiting_count INTEGER NOT NULL,
    cancelled_count INTEGER NOT NULL,
    absent_count INTEGER NOT NULL,
    token_advance_paise INTEGER NOT NULL,
    balance_collected_paise INTEGER NOT NULL,
    cash_paise INTEGER NOT NULL,
    upi_paise INTEGER NOT NULL,
    other_paise INTEGER NOT NULL,
    total_paise INTEGER NOT NULL,
    local_pdf_filename TEXT NOT NULL,
    drive_file_id TEXT,
    drive_folder_path TEXT,
    drive_backup_status TEXT NOT NULL DEFAULT 'NOT_CONFIGURED'
        CHECK (drive_backup_status IN ('NOT_CONFIGURED', 'PENDING_RETRY', 'UPLOADED', 'FAILED')),
    closing_time_display TEXT NOT NULL,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_registers_hosp ON daily_registers(hospital_id, operating_date);

CREATE TABLE IF NOT EXISTS daily_closures (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    doctor_id TEXT NOT NULL REFERENCES doctors(id) ON DELETE CASCADE,
    operating_date TEXT NOT NULL,
    idempotency_key TEXT NOT NULL,
    register_id TEXT NOT NULL REFERENCES daily_registers(id),
    closed_by_staff_id TEXT NOT NULL REFERENCES staff_users(id),
    closed_at TEXT NOT NULL,
    UNIQUE(hospital_id, doctor_id, operating_date),
    UNIQUE(hospital_id, idempotency_key)
);

CREATE TABLE IF NOT EXISTS audit_logs (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    actor_staff_id TEXT,
    actor_name TEXT NOT NULL,
    actor_role TEXT NOT NULL,
    action_type TEXT NOT NULL,
    entity_type TEXT NOT NULL,
    entity_id TEXT NOT NULL,
    summary TEXT NOT NULL,
    created_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_audit_hosp_time ON audit_logs(hospital_id, created_at DESC);

CREATE TABLE IF NOT EXISTS hospital_drive_connections (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL UNIQUE REFERENCES hospitals(id) ON DELETE CASCADE,
    google_email TEXT NOT NULL,
    encrypted_refresh_token TEXT NOT NULL,
    root_folder_id TEXT NOT NULL DEFAULT '',
    folder_path_template TEXT NOT NULL DEFAULT 'DOCTOR VISIT / {HospitalName} / {Year} / {Month} / Daily Register PDFs',
    status TEXT NOT NULL DEFAULT 'CONNECTED' CHECK (status IN ('CONNECTED', 'DISCONNECTED', 'ERROR')),
    connected_by_staff_id TEXT,
    connected_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS hospital_settings (
    hospital_id TEXT PRIMARY KEY REFERENCES hospitals(id) ON DELETE CASCADE,
    retention_policy_days INTEGER NOT NULL DEFAULT 365,
    allow_reception_out_of_station_override INTEGER NOT NULL DEFAULT 1,
    other_payment_enabled INTEGER NOT NULL DEFAULT 0,
    updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS rate_limits (
    bucket_key TEXT PRIMARY KEY,
    window_start_ms INTEGER NOT NULL,
    request_count INTEGER NOT NULL
);
