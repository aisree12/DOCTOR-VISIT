-- One-time clinic onboarding invitations. Only SHA-256 hashes are stored.
CREATE TABLE IF NOT EXISTS clinic_registration_codes (
    id TEXT PRIMARY KEY,
    code_hash TEXT NOT NULL UNIQUE,
    created_at TEXT NOT NULL,
    expires_at TEXT NOT NULL,
    used_at TEXT,
    used_by_hospital_id TEXT
);
CREATE INDEX IF NOT EXISTS idx_clinic_registration_codes_valid
    ON clinic_registration_codes(code_hash, expires_at, used_at);
