CREATE TABLE IF NOT EXISTS queue_sequences (
  hospital_id TEXT NOT NULL,
  doctor_id TEXT NOT NULL,
  operating_date TEXT NOT NULL,
  last_queue_number INTEGER NOT NULL DEFAULT 0 CHECK (last_queue_number >= 0),
  PRIMARY KEY (hospital_id, doctor_id, operating_date)
);

INSERT INTO queue_sequences (hospital_id, doctor_id, operating_date, last_queue_number)
SELECT hospital_id, doctor_id, operating_date, MAX(queue_number)
FROM queue_entries
WHERE queue_number > 0
GROUP BY hospital_id, doctor_id, operating_date
ON CONFLICT(hospital_id, doctor_id, operating_date)
DO UPDATE SET last_queue_number = MAX(last_queue_number, excluded.last_queue_number);
