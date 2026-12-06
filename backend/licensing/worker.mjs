import { ownerDashboardHtml } from "./admin.mjs";

const DAY_MS = 24 * 60 * 60 * 1000;
const TRIAL_DAYS = 90;

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" }
  });
}
function timingSafeEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let out = 0;
  for (let i = 0; i < a.length; i++) out |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return out === 0;
}
function iso(ms) { return new Date(ms).toISOString(); }
function getBearer(request) {
  const value = request.headers.get("authorization") || "";
  return value.startsWith("Bearer ") ? value.slice(7) : "";
}
async function readJson(request) {
  try { return await request.json(); } catch { return null; }
}
function cookieValue(request, name) {
  const cookies = request.headers.get("cookie") || "";
  const item = cookies.split(";").map(value => value.trim()).find(value => value.startsWith(name + "="));
  return item ? item.slice(name.length + 1) : "";
}
function base64Url(bytes) {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/=/g, "").replaceAll("+", "-").replaceAll("/", "_");
}
async function sessionSignature(payload, secret) {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const signature = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(payload));
  return base64Url(new Uint8Array(signature));
}
async function validSession(request, env) {
  if (!env.OWNER_API_TOKEN) return false;
  const token = cookieValue(request, "svanam_owner_session");
  const [expires, signature, extra] = token.split(".");
  if (!expires || !signature || extra || ![...expires].every(char => char >= "0" && char <= "9") || Number(expires) <= Math.floor(Date.now()/1000)) return false;
  const expected = await sessionSignature(expires, env.OWNER_API_TOKEN);
  return timingSafeEqual(signature, expected);
}
async function recordOwnerLoginAttempt(request, env) {
  const ip = request.headers.get("CF-Connecting-IP") || "unknown";
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(ip));
  const ipHash = base64Url(new Uint8Array(digest));
  const now = Date.now();
  const windowStart = now - 15 * 60 * 1000;
  await env.LICENSES.prepare(
    "INSERT INTO owner_login_attempts (ip_hash, window_started_at, attempts) VALUES (?, ?, 1) ON CONFLICT(ip_hash) DO UPDATE SET attempts = CASE WHEN owner_login_attempts.window_started_at <= ? THEN 1 ELSE owner_login_attempts.attempts + 1 END, window_started_at = CASE WHEN owner_login_attempts.window_started_at <= ? THEN ? ELSE owner_login_attempts.window_started_at END"
  ).bind(ipHash, now, windowStart, windowStart, now).run();
  await env.LICENSES.prepare(
    "DELETE FROM owner_login_attempts WHERE window_started_at < ?"
  ).bind(now - 24 * 60 * 60 * 1000).run();
  const row = await env.LICENSES.prepare(
    "SELECT attempts FROM owner_login_attempts WHERE ip_hash = ?"
  ).bind(ipHash).first();
  return Number(row?.attempts || 0) <= 10;
}
async function ownerAuthorized(request, env) {
  if (env.OWNER_API_TOKEN && timingSafeEqual(getBearer(request), env.OWNER_API_TOKEN)) return true;
  return validSession(request, env);
}
function sameOrigin(request) {
  const origin = request.headers.get("origin");
  return !origin || origin === new URL(request.url).origin;
}
async function issuerAuthorized(request, env) {
  return Boolean(env.LICENSE_ISSUER_SECRET) &&
    timingSafeEqual(request.headers.get("x-license-issuer-key") || "", env.LICENSE_ISSUER_SECRET);
}
function validClinicId(value) {
  return typeof value === "string" && /^[A-Za-z0-9_-]{6,100}$/.test(value);
}
async function getLicense(env, clinicId) {
  return env.LICENSES.prepare(
    "SELECT clinic_id, status, trial_started_at, expires_at, activated_at, updated_at FROM clinic_licenses WHERE clinic_id = ?"
  ).bind(clinicId).first();
}
function statusFor(license, now) {
  if (!license) return { found: false, status: "NOT_REGISTERED" };
  const expired = license.status !== "PAID" && Date.parse(license.expires_at) <= now;
  return {
    found: true,
    clinicId: license.clinic_id,
    status: expired ? "EXPIRED" : license.status,
    trialStartedAt: license.trial_started_at,
    expiresAt: license.expires_at,
    daysRemaining: expired ? 0 : Math.max(0, Math.ceil((Date.parse(license.expires_at) - now) / DAY_MS)),
    serverTime: new Date(now).toISOString()
  };
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";
    if (request.method === "OPTIONS") {
      const origin = request.headers.get("origin") || "";
      const allowedOrigin = env.ALLOWED_ORIGIN || "";
      const headers = {
        "access-control-allow-methods": "GET, POST, OPTIONS",
        "access-control-allow-headers": "content-type, authorization",
        "access-control-max-age": "86400",
        "vary": "Origin"
      };
      if (allowedOrigin && origin === allowedOrigin) headers["access-control-allow-origin"] = allowedOrigin;
      return new Response(null, { status: 204, headers });
    }
    if (path === "/owner" && request.method === "GET") {
      return new Response(ownerDashboardHtml, { headers: {
        "content-type": "text/html; charset=utf-8",
        "cache-control": "no-store",
        "content-security-policy": "default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'",
        "x-content-type-options": "nosniff",
        "referrer-policy": "no-referrer"
      }});
    }
    if (path === "/v1/owner/session" && request.method === "GET") {
      return json({ authenticated: await validSession(request, env) });
    }
    if (path === "/v1/owner/session" && request.method === "POST") {
      if (!sameOrigin(request)) return json({ error: "INVALID_ORIGIN" }, 403);
      if (!env.OWNER_API_TOKEN) return json({ error: "OWNER_AUTH_NOT_CONFIGURED" }, 503);
      if (!env.LICENSES) return json({ error: "LICENSING_DATABASE_NOT_CONFIGURED" }, 503);
      if (!await recordOwnerLoginAttempt(request, env)) return json({ error: "TOO_MANY_LOGIN_ATTEMPTS" }, 429);
      const form = new URLSearchParams(await request.text());
      const key = form.get("ownerKey") || "";
      if (!timingSafeEqual(key, env.OWNER_API_TOKEN)) return json({ error: "OWNER_UNAUTHORIZED" }, 401);
      const expires = String(Math.floor(Date.now()/1000) + 8*60*60);
      const signature = await sessionSignature(expires, env.OWNER_API_TOKEN);
      return new Response(JSON.stringify({ authenticated: true }), { status: 200, headers: {
        "content-type": "application/json; charset=utf-8",
        "cache-control": "no-store",
        "set-cookie": "svanam_owner_session=" + expires + "." + signature + "; HttpOnly; Secure; SameSite=Strict; Path=/; Max-Age=28800"
      }});
    }
    if (path === "/v1/owner/logout" && request.method === "POST") {
      if (!sameOrigin(request)) return json({ error: "INVALID_ORIGIN" }, 403);
      return new Response(JSON.stringify({ ok: true }), { headers: {
        "content-type": "application/json; charset=utf-8",
        "cache-control": "no-store",
        "set-cookie": "svanam_owner_session=; HttpOnly; Secure; SameSite=Strict; Path=/; Max-Age=0"
      }});
    }
    if (path === "/health" && request.method === "GET") {
      return json({ service: "svanamsofts-clinic-licensing", ok: true });
    }
    if (!env.LICENSES) return json({ error: "LICENSING_DATABASE_NOT_CONFIGURED" }, 503);

    if (path === "/v1/internal/clinics/register" && request.method === "POST") {
      if (!await issuerAuthorized(request, env)) return json({ error: "UNAUTHORIZED" }, 401);
      const body = await readJson(request);
      const clinicId = body?.clinicId;
      if (!validClinicId(clinicId)) return json({ error: "INVALID_CLINIC_ID" }, 400);
      const existing = await getLicense(env, clinicId);
      if (existing) return json({ license: await statusFor(existing, Date.now()), alreadyRegistered: true });
      const now = Date.now();
      const started = iso(now);
      const expires = iso(now + TRIAL_DAYS * DAY_MS);
      await env.LICENSES.prepare(
        "INSERT OR IGNORE INTO clinic_licenses (clinic_id, status, trial_started_at, expires_at, created_at, updated_at) VALUES (?, 'TRIAL', ?, ?, ?, ?)"
      ).bind(clinicId, started, expires, started, started).run();
      const created = await getLicense(env, clinicId);
      return json({ license: await statusFor(created, Date.now()), alreadyRegistered: false }, 201);
    }

    const internalStatusMatch = path.match(/^\/v1\/internal\/clinics\/([A-Za-z0-9_-]{6,100})\/status$/);
    if (internalStatusMatch && request.method === "GET") {
      if (!await issuerAuthorized(request, env)) return json({ error: "UNAUTHORIZED" }, 401);
      const license = await getLicense(env, internalStatusMatch[1]);
      return json(await statusFor(license, Date.now()));
    }

    const internalStatusMatch = path.match(/^\/v1\/internal\/clinics\/([A-Za-z0-9_-]{6,100})\/status$/);
    if (internalStatusMatch && request.method === "GET") {
      if (!await issuerAuthorized(request, env)) return json({ error: "UNAUTHORIZED" }, 401);
      const license = await getLicense(env, internalStatusMatch[1]);
      return json(await statusFor(license, Date.now()));
    }

    if (path === "/v1/owner/clinics/extend" && request.method === "POST") {
      if (!sameOrigin(request) && cookieValue(request, "svanam_owner_session")) return json({ error: "INVALID_ORIGIN" }, 403);
      if (!await ownerAuthorized(request, env)) return json({ error: "OWNER_UNAUTHORIZED" }, 401);
      const body = await readJson(request);
      const clinicId = body?.clinicId;
      const days = Number(body?.days);
      const reason = typeof body?.reason === "string" ? body.reason.trim().slice(0, 500) : "";
      if (!validClinicId(clinicId) || ![7, 15, 30, 60].includes(days) || !reason) {
        return json({ error: "INVALID_EXTENSION_REQUEST", allowedDays: [7, 15, 30, 60] }, 400);
      }
      const current = await getLicense(env, clinicId);
      if (!current) return json({ error: "CLINIC_LICENSE_NOT_FOUND" }, 404);
      const now = Date.now();
      const base = Math.max(now, Date.parse(current.expires_at));
      const newExpiry = iso(base + days * DAY_MS);
      const updatedAt = iso(now);
      // D1 batch makes the entitlement change and its audit record one transaction.
      await env.LICENSES.batch([
        env.LICENSES.prepare(
          "UPDATE clinic_licenses SET status = 'TRIAL', expires_at = ?, updated_at = ? WHERE clinic_id = ?"
        ).bind(newExpiry, updatedAt, clinicId),
        env.LICENSES.prepare(
          "INSERT INTO license_audit (clinic_id, action, days_added, reason, occurred_at) VALUES (?, 'EXTEND_TRIAL', ?, ?, ?)"
        ).bind(clinicId, days, reason, updatedAt)
      ]);
      return json({ license: await statusFor(await getLicense(env, clinicId), now) });
    }

    if (path === "/v1/owner/clinics/activate" && request.method === "POST") {
      if (!sameOrigin(request) && cookieValue(request, "svanam_owner_session")) return json({ error: "INVALID_ORIGIN" }, 403);
      if (!await ownerAuthorized(request, env)) return json({ error: "OWNER_UNAUTHORIZED" }, 401);
      const body = await readJson(request);
      const clinicId = body?.clinicId;
      const reason = typeof body?.reason === "string" ? body.reason.trim().slice(0, 500) : "";
      if (!validClinicId(clinicId) || !reason) return json({ error: "INVALID_ACTIVATION_REQUEST" }, 400);
      const current = await getLicense(env, clinicId);
      if (!current) return json({ error: "CLINIC_LICENSE_NOT_FOUND" }, 404);
      const now = iso(Date.now());
      // Keep paid activation and its audit entry atomic as well.
      await env.LICENSES.batch([
        env.LICENSES.prepare(
          "UPDATE clinic_licenses SET status = 'PAID', activated_at = ?, updated_at = ? WHERE clinic_id = ?"
        ).bind(now, now, clinicId),
        env.LICENSES.prepare(
          "INSERT INTO license_audit (clinic_id, action, days_added, reason, occurred_at) VALUES (?, 'ACTIVATE_PAID', 0, ?, ?)"
        ).bind(clinicId, reason, now)
      ]);
      return json({ license: await statusFor(await getLicense(env, clinicId), Date.now()) });
    }

    if (path === "/v1/owner/clinics" && request.method === "GET") {
      if (!await ownerAuthorized(request, env)) return json({ error: "OWNER_UNAUTHORIZED" }, 401);
      const query = (url.searchParams.get("q") || "").trim().slice(0, 100);
      const limit = Math.min(50, Math.max(1, Number(url.searchParams.get("limit")) || 25));
      const result = query
        ? await env.LICENSES.prepare(
            "SELECT clinic_id, status, trial_started_at, expires_at, activated_at, updated_at FROM clinic_licenses WHERE instr(clinic_id, ?) > 0 ORDER BY updated_at DESC LIMIT ?"
          ).bind(query, limit).all()
        : await env.LICENSES.prepare(
            "SELECT clinic_id, status, trial_started_at, expires_at, activated_at, updated_at FROM clinic_licenses ORDER BY updated_at DESC LIMIT ?"
          ).bind(limit).all();
      const now = Date.now();
      return json({
        clinics: (result.results || []).map(row => ({
          ...statusFor(row, now),
          activatedAt: row.activated_at,
          updatedAt: row.updated_at
        })),
        count: (result.results || []).length,
        limit
      });
    }

    if (path === "/v1/owner/clinics/audit" && request.method === "GET") {
      if (!await ownerAuthorized(request, env)) return json({ error: "OWNER_UNAUTHORIZED" }, 401);
      const clinicId = url.searchParams.get("clinicId") || "";
      if (!validClinicId(clinicId)) return json({ error: "INVALID_CLINIC_ID" }, 400);
      const limit = Math.min(100, Math.max(1, Number(url.searchParams.get("limit")) || 25));
      const result = await env.LICENSES.prepare(
        "SELECT id, action, days_added, reason, occurred_at FROM license_audit WHERE clinic_id = ? ORDER BY occurred_at DESC, id DESC LIMIT ?"
      ).bind(clinicId, limit).all();
      return json({ clinicId, audit: result.results || [] });
    }

    if (path === "/v1/owner/clinics/status" && request.method === "GET") {
      if (!await ownerAuthorized(request, env)) return json({ error: "OWNER_UNAUTHORIZED" }, 401);
      const clinicId = url.searchParams.get("clinicId") || "";
      if (!validClinicId(clinicId)) return json({ error: "INVALID_CLINIC_ID" }, 400);
      return json(await statusFor(await getLicense(env, clinicId), Date.now()));
    }
    return json({ error: "NOT_FOUND" }, 404);
  }
};

export { statusFor, validClinicId, TRIAL_DAYS };
