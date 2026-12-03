CREATE TABLE IF NOT EXISTS patient_arrival_checkins (
  appointment_id TEXT PRIMARY KEY,
  hospital_id TEXT NOT NULL,
  arrived_at TEXT NOT NULL,
  arrived_by_staff_id TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_patient_arrival_checkins_hospital
  ON patient_arrival_checkins(hospital_id, arrived_at);
