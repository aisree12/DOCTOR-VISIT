-- DOCTOR APPOINTMENTS: consultation timer fields, hospital-issued timing, and automatic next-3 queue alerts.

ALTER TABLE queue_entries ADD COLUMN issued_timing_label TEXT NOT NULL DEFAULT '';
ALTER TABLE queue_entries ADD COLUMN consult_started_at TEXT;
ALTER TABLE queue_entries ADD COLUMN consult_ended_at TEXT;
ALTER TABLE queue_entries ADD COLUMN actual_duration_seconds INTEGER NOT NULL DEFAULT 0;
ALTER TABLE queue_entries ADD COLUMN alert_status TEXT NOT NULL DEFAULT 'NONE';
ALTER TABLE queue_entries ADD COLUMN alert_turn_key TEXT NOT NULL DEFAULT '';
ALTER TABLE queue_entries ADD COLUMN last_alerted_at TEXT;
ALTER TABLE queue_entries ADD COLUMN alert_acknowledged_at TEXT;

CREATE TABLE IF NOT EXISTS queue_alerts (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    doctor_id TEXT NOT NULL REFERENCES doctors(id) ON DELETE CASCADE,
    operating_date TEXT NOT NULL,
    appointment_id TEXT NOT NULL REFERENCES appointments(id) ON DELETE CASCADE,
    booking_ref TEXT NOT NULL,
    queue_number INTEGER NOT NULL,
    patient_name TEXT NOT NULL,
    turn_key TEXT NOT NULL,
    channel TEXT NOT NULL DEFAULT 'IN_APP_QUEUE_ALERT',
    message_text TEXT NOT NULL,
    status TEXT NOT NULL CHECK (status IN ('QUEUED_RETRY', 'SENT', 'DELIVERED')),
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL,
    UNIQUE(appointment_id, turn_key)
);

CREATE INDEX IF NOT EXISTS idx_queue_alerts_hosp_date
    ON queue_alerts(hospital_id, operating_date, updated_at);
