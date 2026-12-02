-- DOCTOR VISIT: persist the clinic-selected consultation session for each booking.
-- Existing bookings are assigned a legacy session label and remain readable.
ALTER TABLE appointments ADD COLUMN session_id TEXT NOT NULL DEFAULT 'LEGACY';
ALTER TABLE appointments ADD COLUMN session_name TEXT NOT NULL DEFAULT 'Clinic session';
ALTER TABLE appointments ADD COLUMN session_start_minutes INTEGER NOT NULL DEFAULT 540;
ALTER TABLE appointments ADD COLUMN session_end_minutes INTEGER NOT NULL DEFAULT 780;

CREATE INDEX IF NOT EXISTS idx_appointments_session
  ON appointments(hospital_id, doctor_id, operating_date, session_id);
