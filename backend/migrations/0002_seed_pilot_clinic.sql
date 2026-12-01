-- Seed static role lookup values only. No clinic or doctor demo records are inserted into production D1.
INSERT OR IGNORE INTO staff_roles (role_code, display_name) VALUES
  ('ADMIN', 'Hospital Administrator'),
  ('DOCTOR', 'Doctor'),
  ('RECEPTIONIST', 'Receptionist');
