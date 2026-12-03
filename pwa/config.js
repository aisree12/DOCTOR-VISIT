// DOCTOR APPOINTMENT PWA runtime configuration.
// Keep the Worker origin only; do not add /api or a trailing slash.
window.DOCTOR_VISIT_API_BASE = window.DOCTOR_VISIT_API_BASE || 'https://doctor-appointment-hospital-api.ezygames1234.workers.dev';
window.DOCTOR_APPOINTMENTS_API_BASE = window.DOCTOR_APPOINTMENTS_API_BASE || window.DOCTOR_VISIT_API_BASE;
