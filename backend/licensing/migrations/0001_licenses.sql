CREATE TABLE IF NOT EXISTS clinic_licenses (
  clinic_id TEXT PRIMARY KEY,
  status TEXT NOT NULL CHECK (status IN ('TRIAL', 'PAID', 'SUSPENDED')),
  trial_started_at TEXT NOT NULL,
  expires_at TEXT NOT NULL,
  activated_at TEXT,
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_clinic_licenses_status_expiry
  ON clinic_licenses(status, expires_at);

CREATE TABLE IF NOT EXISTS license_audit (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  clinic_id TEXT NOT NULL,
  action TEXT NOT NULL CHECK (action IN ('EXTEND_TRIAL', 'ACTIVATE_PAID', 'SUSPEND', 'REINSTATE')),
  days_added INTEGER NOT NULL DEFAULT 0,
  reason TEXT NOT NULL,
  occurred_at TEXT NOT NULL,
  FOREIGN KEY (clinic_id) REFERENCES clinic_licenses(clinic_id)
);

CREATE INDEX IF NOT EXISTS idx_license_audit_clinic_time
  ON license_audit(clinic_id, occurred_at);
