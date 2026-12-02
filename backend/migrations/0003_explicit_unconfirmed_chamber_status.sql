-- Add an explicit unknown chamber state. A missing status must never imply the doctor is in chamber.
CREATE TABLE doctor_availability_new (
    id TEXT PRIMARY KEY,
    hospital_id TEXT NOT NULL REFERENCES hospitals(id) ON DELETE CASCADE,
    doctor_id TEXT NOT NULL REFERENCES doctors(id) ON DELETE CASCADE,
    operating_date TEXT NOT NULL,
    end_date TEXT NOT NULL,
    location_status TEXT NOT NULL DEFAULT 'NOT_CONFIRMED'
        CHECK (location_status IN ('IN_TOWN', 'OUT_OF_STATION', 'NOT_CONFIRMED')),
    chamber_status TEXT NOT NULL DEFAULT 'NOT_CONFIRMED'
        CHECK (chamber_status IN ('IN_CHAMBER_ACTIVE', 'PAUSED_NOT_IN_CHAMBER', 'DELAYED', 'NOT_CONFIRMED')),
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

INSERT INTO doctor_availability_new (
    id, hospital_id, doctor_id, operating_date, end_date, location_status, chamber_status,
    schedule_visible, is_holiday_or_leave, break_active, break_minutes, delay_minutes,
    blocked_reason, updated_by_staff_id, updated_at
)
SELECT
    id, hospital_id, doctor_id, operating_date, end_date, location_status, chamber_status,
    schedule_visible, is_holiday_or_leave, break_active, break_minutes, delay_minutes,
    blocked_reason, updated_by_staff_id, updated_at
FROM doctor_availability;

DROP TABLE doctor_availability;
ALTER TABLE doctor_availability_new RENAME TO doctor_availability;
CREATE INDEX idx_doc_avail_lookup ON doctor_availability(hospital_id, doctor_id, operating_date, end_date);
