-- Seed reference roles and initial Vijayapura pilot hospital & doctor metadata.
-- Note: NO hard-coded staff passwords or backdoor accounts are seeded here.
-- Hospital administrators claim their initial account via POST /api/auth/bootstrap-admin.

INSERT OR IGNORE INTO staff_roles (role_code, display_name) VALUES
  ('ADMIN', 'Hospital Administrator'),
  ('DOCTOR', 'Doctor'),
  ('RECEPTIONIST', 'Receptionist');

INSERT OR IGNORE INTO hospitals (
  id, name, branch_place, address, contact_number,
  booking_link, qr_payload, upi_id, upi_recipient_name,
  consultation_fee_paise, default_token_advance_paise, active_session_name,
  created_at, updated_at
) VALUES (
  'hosp_vijayapura_01',
  'Sri Siddheshwara Clinic',
  'Station Road, Vijayapura',
  'Near Gandhi Chowk, Station Road, Vijayapura, Karnataka 586101',
  '+91 8352 250142',
  'https://doctorappointments.svanamsofts.com/c/sri-siddheshwara-vijayapura',
  'DOCTORAPPOINTMENTS:HOSPITAL:hosp_vijayapura_01:https://doctorappointments.svanamsofts.com/c/sri-siddheshwara-vijayapura',
  'siddheshwaraclinic@sbi',
  'Sri Siddheshwara Clinic Vijayapura',
  30000,
  10000,
  'Morning OPD (09:00 AM - 01:00 PM)',
  '2026-12-01T03:30:00Z',
  '2026-12-01T03:30:00Z'
);

INSERT OR IGNORE INTO hospital_branches (
  id, hospital_id, branch_name, place, address, contact_number, is_primary, created_at
) VALUES (
  'branch_vjp_main',
  'hosp_vijayapura_01',
  'Main Clinic',
  'Station Road, Vijayapura',
  'Near Gandhi Chowk, Station Road, Vijayapura, Karnataka 586101',
  '+91 8352 250142',
  1,
  '2026-12-01T03:30:00Z'
);

INSERT OR IGNORE INTO doctors (
  id, hospital_id, name, speciality, qualification, registration_number,
  published_contact_number, publish_contact_to_patients, avg_consult_minutes,
  active, created_at, updated_at
) VALUES (
  'doc_kulkarni_01',
  'hosp_vijayapura_01',
  'Dr. Raghavendra Kulkarni',
  'General Medicine & Family Physician',
  'MBBS, MD (General Medicine)',
  'KMC-48219',
  '+91 94481 22019',
  0,
  12,
  1,
  '2026-12-01T03:30:00Z',
  '2026-12-01T03:30:00Z'
);

INSERT OR IGNORE INTO doctor_locations (
  id, hospital_id, doctor_id, location_name, address, is_default
) VALUES (
  'dloc_vjp_01',
  'hosp_vijayapura_01',
  'doc_kulkarni_01',
  'Main Chamber - Station Road',
  'Near Gandhi Chowk, Station Road, Vijayapura',
  1
);

INSERT OR IGNORE INTO doctor_schedules (
  id, hospital_id, doctor_id, day_of_week, session_name, start_minutes, end_minutes, extended_minutes, active
) VALUES (
  'sched_vjp_mon',
  'hosp_vijayapura_01',
  'doc_kulkarni_01',
  1,
  'Morning OPD',
  540,
  780,
  0,
  1
);

INSERT OR IGNORE INTO hospital_settings (
  hospital_id, retention_policy_days, allow_reception_out_of_station_override, other_payment_enabled, updated_at
) VALUES (
  'hosp_vijayapura_01',
  365,
  1,
  0,
  '2026-12-01T03:30:00Z'
);

-- Second clinic for directory & multi-hospital isolation verification
INSERT OR IGNORE INTO hospitals (
  id, name, branch_place, address, contact_number,
  booking_link, qr_payload, upi_id, upi_recipient_name,
  consultation_fee_paise, default_token_advance_paise, active_session_name,
  created_at, updated_at
) VALUES (
  'hosp_indi_02',
  'Basaveshwara Rural Health Care',
  'Indi Road, Vijayapura District',
  'Main Market Road, Indi, Vijayapura, Karnataka 586209',
  '+91 8359 224810',
  'https://doctorappointments.svanamsofts.com/c/basaveshwara-indi',
  'DOCTORAPPOINTMENTS:HOSPITAL:hosp_indi_02:https://doctorappointments.svanamsofts.com/c/basaveshwara-indi',
  'basaveshwaraclinic@ybl',
  'Basaveshwara Rural Health Care',
  25000,
  10000,
  'Morning OPD (09:30 AM - 01:30 PM)',
  '2026-12-01T03:30:00Z',
  '2026-12-01T03:30:00Z'
);

INSERT OR IGNORE INTO doctors (
  id, hospital_id, name, speciality, qualification, registration_number,
  published_contact_number, publish_contact_to_patients, avg_consult_minutes,
  active, created_at, updated_at
) VALUES (
  'doc_patil_02',
  'hosp_indi_02',
  'Dr. Mallikarjun Patil',
  'General Physician & Child Care',
  'MBBS, DCH',
  'KMC-53104',
  '+91 98450 71204',
  1,
  10,
  1,
  '2026-12-01T03:30:00Z',
  '2026-12-01T03:30:00Z'
);

INSERT OR IGNORE INTO hospital_settings (
  hospital_id, retention_policy_days, allow_reception_out_of_station_override, other_payment_enabled, updated_at
) VALUES (
  'hosp_indi_02',
  365,
  1,
  0,
  '2026-12-01T03:30:00Z'
);
