// DOCTOR APPOINTMENTS PWA runtime configuration.
// Before deployment, replace the origin with the deployed Cloudflare Worker origin,
// Keep the origin only; do not add /api or a trailing slash.
window.DOCTOR_VISIT_API_BASE = window.DOCTOR_VISIT_API_BASE || 'https://doctor-appointments-api.shrishailpujeri369.workers.dev';
window.DOCTOR_APPOINTMENTS_API_BASE = window.DOCTOR_APPOINTMENTS_API_BASE || window.DOCTOR_VISIT_API_BASE;
