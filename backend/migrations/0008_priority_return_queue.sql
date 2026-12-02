-- A patient who returns after being marked absent rejoins at the front of the waiting queue.
ALTER TABLE queue_entries ADD COLUMN is_priority_return INTEGER NOT NULL DEFAULT 0;
CREATE INDEX IF NOT EXISTS idx_queue_priority_return
    ON queue_entries(hospital_id, doctor_id, operating_date, status, is_priority_return);
