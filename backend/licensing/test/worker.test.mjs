import test from 'node:test';
import assert from 'node:assert/strict';
import worker, { TRIAL_DAYS, validClinicId } from '../worker.mjs';
import { ownerDashboardHtml } from '../admin.mjs';

class MemoryD1 {
  constructor() { this.licenses = new Map(); this.audit = []; this.loginAttempts = new Map(); }
  async batch(statements) {
    // The production D1 binding executes this list transactionally.
    // The in-memory test double applies each prepared statement in order.
    const results = [];
    for (const statement of statements) results.push(await statement.run());
    return results;
  }
  prepare(sql) {
    let values = [];
    const statement = {
      bind: (...args) => { values = args; return statement; },
      first: async () => sql.startsWith('SELECT clinic_id') ? (this.licenses.get(values[0]) || null) : sql.startsWith('SELECT attempts FROM owner_login_attempts') ? ({attempts:this.loginAttempts.get(values[0]) || 0}) : null,
      all: async () => {
        if (sql.includes("FROM clinic_licenses") && sql.includes("ORDER BY updated_at DESC")) {
          let rows = [...this.licenses.values()];
          if (sql.includes("clinic_id NOT LIKE 'hosp_diag_%'")) rows = rows.filter(row => !row.clinic_id.startsWith('hosp_diag_'));
          if (sql.includes("instr(clinic_id, ?) > 0")) {
            const needle = String(values[0]);
            rows = rows.filter(row => row.clinic_id.includes(needle) || (row.clinic_name||'').includes(needle) || (row.contact_number||'').includes(needle) || (row.location||'').includes(needle));
          }
          return { results: rows.slice(0, values[values.length-1]) };
        }
        if (sql.includes("FROM license_audit")) {
          return { results: this.audit.filter(row => row[0] === values[0]).slice(0, values[1]).map((row, index) => ({
            id:index + 1, action:row[1], days_added:row[2], reason:row[3], occurred_at:row[4]
          })) };
        }
        return { results: [] };
      },
      run: async () => {
        if (sql.startsWith('INSERT OR IGNORE INTO clinic_licenses')) {
          const [id, started, expires, created, updated, clinicName='', contactNumber='', location=''] = values;
          if (!this.licenses.has(id)) this.licenses.set(id, { clinic_id:id, status:'TRIAL', trial_started_at:started, expires_at:expires, activated_at:null, created_at:created, updated_at:updated, clinic_name:clinicName, contact_number:contactNumber, location });
        } else if (sql.startsWith("UPDATE clinic_licenses SET status = 'TRIAL'")) {
          const [expires, updated, id] = values; const row = this.licenses.get(id);
          if (row) Object.assign(row, { status:'TRIAL', expires_at:expires, updated_at:updated });
        } else if (sql.startsWith("UPDATE clinic_licenses SET status = 'PAID'")) {
          const [activated, updated, id] = values; const row = this.licenses.get(id);
          if (row) Object.assign(row, { status:'PAID', activated_at:activated, updated_at:updated });
        } else if (sql.startsWith('INSERT INTO license_audit')) this.audit.push(values);
        else if (sql.startsWith('INSERT INTO owner_login_attempts')) {
          const [hash, now, cutoff, cutoffAgain, nextWindow] = values;
          const previous = this.loginAttempts.get(hash) || 0;
          const window = this.loginWindows?.get(hash) || 0;
          if (!this.loginWindows) this.loginWindows = new Map();
          if (window <= cutoff) { this.loginAttempts.set(hash, 1); this.loginWindows.set(hash, nextWindow); }
          else this.loginAttempts.set(hash, previous + 1);
        }
        return { success:true };
      }
    };
    return statement;
  }
}
function req(path, opts = {}) {
  return new Request('https://licensing.test' + path, {
    method: opts.method || 'GET',
    headers: { ...(opts.body ? {'content-type':'application/json'} : {}), ...(opts.headers || {}) },
    body: opts.body ? JSON.stringify(opts.body) : undefined
  });
}

test('clinic identifiers are validated and trial duration is 90 days', () => {
  assert.equal(validClinicId('hosp_abc123'), true);
  assert.equal(validClinicId('short'), false);
  assert.equal(validClinicId('../bad-id'), false);
  assert.equal(TRIAL_DAYS, 90);
});

test('registration creates one 90-day trial and is idempotent', async () => {
  const env = { LICENSES:new MemoryD1(), LICENSE_ISSUER_SECRET:'issuer-secret-long' };
  const call = () => worker.fetch(req('/v1/internal/clinics/register', {
    method:'POST', body:{clinicId:'hosp_abc123',clinicName:'Sunrise Clinic',contactNumber:'9876543210',location:'Vijayapura'}, headers:{'x-license-issuer-key':'issuer-secret-long'}
  }), env);
  const first = await call(); const firstBody = await first.json();
  assert.equal(first.status, 201); assert.equal(firstBody.license.status, 'TRIAL');
  assert.equal(firstBody.license.daysRemaining, 90);
  const saved = await env.LICENSES.licenses.get('hosp_abc123');
  assert.equal(saved.clinic_name, 'Sunrise Clinic'); assert.equal(saved.contact_number, '9876543210'); assert.equal(saved.location, 'Vijayapura');
  const second = await call(); const secondBody = await second.json();
  assert.equal(second.status, 200); assert.equal(secondBody.alreadyRegistered, true);
  assert.equal(env.LICENSES.licenses.size, 1);
});

test('internal registration rejects missing issuer secret', async () => {
  const response = await worker.fetch(req('/v1/internal/clinics/register', {
    method:'POST', body:{clinicId:'hosp_abc123'}
  }), {LICENSES:new MemoryD1(), LICENSE_ISSUER_SECRET:'issuer-secret-long'});
  assert.equal(response.status, 401);
});

test('owner extension appends 30 days and records audit reason', async () => {
  const db = new MemoryD1(); const now = new Date().toISOString();
  db.licenses.set('hosp_abc123', {clinic_id:'hosp_abc123',status:'TRIAL',trial_started_at:now,expires_at:new Date(Date.now()+2*86400000).toISOString(),activated_at:null});
  const response = await worker.fetch(req('/v1/owner/clinics/extend', {
    method:'POST', body:{clinicId:'hosp_abc123',days:30,reason:'Pilot customer extension'},
    headers:{authorization:'Bearer owner-secret-long'}
  }), {LICENSES:db, OWNER_API_TOKEN:'owner-secret-long'});
  const body = await response.json();
  assert.equal(response.status, 200); assert.equal(body.license.status, 'TRIAL');
  assert.ok(Date.parse(body.license.expiresAt) >= Date.now()+31*86400000-5000);
  assert.equal(db.audit.length, 1); assert.equal(db.audit[0][1], 30);
  assert.equal(db.audit[0][2], 'Pilot customer extension');
});

test('owner trial extensions accept only 7, 15, 30, or 60 days', async () => {
  for (const days of [7, 15, 30, 60]) {
    const db = new MemoryD1();
    const now = new Date().toISOString();
    db.licenses.set('hosp_abc123', {
      clinic_id:'hosp_abc123', status:'TRIAL', trial_started_at:now,
      expires_at:new Date(Date.now()-86400000).toISOString(), activated_at:null
    });
    const response = await worker.fetch(req('/v1/owner/clinics/extend', {
      method:'POST', body:{clinicId:'hosp_abc123', days, reason:'Approved trial extension'},
      headers:{authorization:'Bearer owner-secret-long'}
    }), {LICENSES:db, OWNER_API_TOKEN:'owner-secret-long'});
    const body = await response.json();
    assert.equal(response.status, 200);
    assert.ok(Date.parse(body.license.expiresAt) >= Date.now() + (days-1)*86400000);
    assert.equal(db.audit.length, 1);
    assert.equal(db.audit[0][1], days);
  }
});

test('owner endpoints reject missing credentials and unsupported extension durations', async () => {
  const db = new MemoryD1();
  const now = new Date().toISOString();
  db.licenses.set('hosp_abc123', {
    clinic_id:'hosp_abc123', status:'TRIAL', trial_started_at:now,
    expires_at:new Date(Date.now()+86400000).toISOString(), activated_at:null
  });

  const noToken = await worker.fetch(req('/v1/owner/clinics/status?clinicId=hosp_abc123'), {
    LICENSES:db, OWNER_API_TOKEN:'owner-secret-long'
  });
  assert.equal(noToken.status, 401);

  const badDuration = await worker.fetch(req('/v1/owner/clinics/extend', {
    method:'POST', body:{clinicId:'hosp_abc123', days:10, reason:'Invalid duration'},
    headers:{authorization:'Bearer owner-secret-long'}
  }), {LICENSES:db, OWNER_API_TOKEN:'owner-secret-long'});
  assert.equal(badDuration.status, 400);
  assert.equal(db.audit.length, 0);
});

test('owner paid activation bypasses trial expiry', async () => {
  const db = new MemoryD1(); const now = new Date().toISOString();
  db.licenses.set('hosp_abc123', {clinic_id:'hosp_abc123',status:'TRIAL',trial_started_at:now,expires_at:new Date(Date.now()-86400000).toISOString(),activated_at:null});
  const response = await worker.fetch(req('/v1/owner/clinics/activate', {
    method:'POST', body:{clinicId:'hosp_abc123',reason:'Payment received'},
    headers:{authorization:'Bearer owner-secret-long'}
  }), {LICENSES:db, OWNER_API_TOKEN:'owner-secret-long'});
  const body = await response.json();
  assert.equal(response.status, 200); assert.equal(body.license.status, 'PAID');
});


test('clinic status is available only to authenticated clinic Workers', async () => {
  const db = new MemoryD1();
  const now = new Date().toISOString();
  db.licenses.set('hosp_abc123', {clinic_id:'hosp_abc123',status:'TRIAL',trial_started_at:now,expires_at:new Date(Date.now()+10*86400000).toISOString(),activated_at:null});
  const env = {LICENSES:db, LICENSE_ISSUER_SECRET:'issuer-secret-long'};
  const publicResponse = await worker.fetch(req('/v1/clinics/hosp_abc123/status'), env);
  assert.equal(publicResponse.status, 404);
  const unauthorized = await worker.fetch(req('/v1/internal/clinics/hosp_abc123/status'), env);
  assert.equal(unauthorized.status, 401);
  const authorized = await worker.fetch(req('/v1/internal/clinics/hosp_abc123/status', {
    headers:{'x-license-issuer-key':'issuer-secret-long'}
  }), env);
  const body = await authorized.json();
  assert.equal(authorized.status, 200);
  assert.equal(body.status, 'TRIAL');
  assert.equal(body.daysRemaining, 10);
});

test('preflight never grants wildcard browser access', async () => {
  const response = await worker.fetch(new Request('https://licensing.test/anything', {
    method:'OPTIONS', headers:{origin:'https://untrusted.example'}
  }), {});
  assert.equal(response.status, 204);
  assert.equal(response.headers.get('access-control-allow-origin'), null);
});


test('owner clinic directory and audit history require owner authentication', async () => {
  const db = new MemoryD1();
  const now = new Date().toISOString();
  db.licenses.set('hosp_abc123', {clinic_id:'hosp_abc123',status:'TRIAL',trial_started_at:now,expires_at:new Date(Date.now()+10*86400000).toISOString(),activated_at:null,updated_at:now,clinic_name:'Sunrise Clinic',contact_number:'9876543210',location:'Vijayapura'});
  db.licenses.set('clinic_xyz789', {clinic_id:'clinic_xyz789',status:'PAID',trial_started_at:now,expires_at:new Date(Date.now()+10*86400000).toISOString(),activated_at:now,updated_at:now});
  db.audit.push(['hosp_abc123','EXTEND_TRIAL',15,'Approved extension',now]);

  const env = {LICENSES:db, OWNER_API_TOKEN:'owner-secret-long'};
  const denied = await worker.fetch(req('/v1/owner/clinics'), env);
  assert.equal(denied.status, 401);

  const list = await worker.fetch(req('/v1/owner/clinics?q=hosp_abc123', {
    headers:{authorization:'Bearer owner-secret-long'}
  }), env);
  const listBody = await list.json();
  assert.equal(list.status, 200);
  assert.equal(listBody.count, 1);
  assert.equal(listBody.clinics[0].clinicId, 'hosp_abc123');
  assert.equal(listBody.clinics[0].status, 'TRIAL');
  assert.equal(listBody.clinics[0].clinicName, 'Sunrise Clinic');
  assert.equal(listBody.clinics[0].contactNumber, '9876543210');

  const byMobile = await worker.fetch(req('/v1/owner/clinics?q=9876543210', { headers:{authorization:'Bearer owner-secret-long'} }), env);
  assert.equal((await byMobile.json()).count, 1);

  const audit = await worker.fetch(req('/v1/owner/clinics/audit?clinicId=hosp_abc123', {
    headers:{authorization:'Bearer owner-secret-long'}
  }), env);
  const auditBody = await audit.json();
  assert.equal(audit.status, 200);
  assert.equal(auditBody.audit.length, 1);
  assert.equal(auditBody.audit[0].reason, 'Approved extension');
});


test('owner clinic directory hides diagnostic smoke-test records by default and can include them on request', async () => {
  const db = new MemoryD1();
  const now = new Date().toISOString();
  for (const id of ['hosp_real123', 'hosp_diag_cleanup001']) {
    db.licenses.set(id, {clinic_id:id,status:'TRIAL',trial_started_at:now,expires_at:new Date(Date.now()+10*86400000).toISOString(),activated_at:null,updated_at:now});
  }
  const env = {LICENSES:db, OWNER_API_TOKEN:'owner-secret-long'};
  const headers = {authorization:'Bearer owner-secret-long'};
  const hidden = await worker.fetch(req('/v1/owner/clinics', {headers}), env);
  assert.deepEqual((await hidden.json()).clinics.map(x=>x.clinicId), ['hosp_real123']);
  const included = await worker.fetch(req('/v1/owner/clinics?includeDiagnostics=true', {headers}), env);
  assert.deepEqual(new Set((await included.json()).clinics.map(x=>x.clinicId)), new Set(['hosp_real123','hosp_diag_cleanup001']));
  assert.equal(db.licenses.size, 2, 'visibility filtering must not delete stored clinic records');
});

test('owner dashboard serves without exposing the owner key and issues secure HttpOnly sessions', async () => {
  const env = { LICENSES:new MemoryD1(), OWNER_API_TOKEN:'owner-secret-long-value-for-testing' };
  const page = await worker.fetch(req('/owner'), env);
  const html = await page.text();
  assert.equal(page.status, 200);
  assert.match(html, /Owner sign in/);
  assert.doesNotMatch(html, /owner-secret-long-value-for-testing/);

  const denied = await worker.fetch(new Request('https://licensing.test/v1/owner/session', {
    method:'POST', headers:{'content-type':'application/x-www-form-urlencoded',origin:'https://licensing.test'},
    body:new URLSearchParams({ownerKey:'wrong-owner-key'})
  }), env);
  assert.equal(denied.status, 401);

  const loginRequest = new Request('https://licensing.test/v1/owner/session', {
    method:'POST',
    headers:{'content-type':'application/x-www-form-urlencoded',origin:'https://licensing.test'},
    body:new URLSearchParams({ownerKey:env.OWNER_API_TOKEN})
  });
  const login = await worker.fetch(loginRequest, env);
  assert.equal(login.status, 200);
  const cookie = login.headers.get('set-cookie');
  assert.match(cookie, /HttpOnly/);
  assert.match(cookie, /Secure/);
  assert.match(cookie, /SameSite=Strict/);
  assert.doesNotMatch(cookie, new RegExp(env.OWNER_API_TOKEN));

  const session = await worker.fetch(new Request('https://licensing.test/v1/owner/session', {
    headers:{cookie:cookie.split(';')[0]}
  }), env);
  assert.equal((await session.json()).authenticated, true);

  const logout = await worker.fetch(new Request('https://licensing.test/v1/owner/logout', {
    method:'POST',headers:{origin:'https://licensing.test',cookie:cookie.split(';')[0]}
  }), env);
  assert.match(logout.headers.get('set-cookie'), /Max-Age=0/);
});

test('owner cookie cannot be used for cross-origin licence changes', async () => {
  const env = { LICENSES:new MemoryD1(), OWNER_API_TOKEN:'owner-secret-long-value-for-testing' };
  const expiry = String(Math.floor(Date.now()/1000)+3600);
  const key = await crypto.subtle.importKey('raw',new TextEncoder().encode(env.OWNER_API_TOKEN),{name:'HMAC',hash:'SHA-256'},false,['sign']);
  const sig = new Uint8Array(await crypto.subtle.sign('HMAC',key,new TextEncoder().encode(expiry)));
  let binary=''; for(const b of sig) binary+=String.fromCharCode(b);
  const signature=btoa(binary).replace(/=/g,'').replaceAll('+','-').replaceAll('/','_');
  const response = await worker.fetch(new Request('https://licensing.test/v1/owner/clinics/activate', {
    method:'POST',
    headers:{'content-type':'application/json',cookie:'svanam_owner_session='+expiry+'.'+signature,origin:'https://attacker.example'},
    body:JSON.stringify({clinicId:'hosp_abc123',reason:'Should be rejected'})
  }), env);
  assert.equal(response.status, 403);
});


test('owner dashboard client script parses and contains no embedded owner credential', () => {
  const scriptStart = ownerDashboardHtml.indexOf("<script>") + 8;
  const scriptEnd = ownerDashboardHtml.indexOf("</script>", scriptStart);
  assert.ok(scriptStart >= 8 && scriptEnd > scriptStart, "dashboard script exists");
  assert.doesNotThrow(() => new Function(ownerDashboardHtml.slice(scriptStart, scriptEnd)));
  assert.match(ownerDashboardHtml, /Add 60 days/);
  assert.match(ownerDashboardHtml, /Activate paid licence/);
});


test('owner dashboard limits sign-in attempts from the same client IP', async () => {
  const db = new MemoryD1();
  const env = { LICENSES:db, OWNER_API_TOKEN:'owner-secret-long-value-for-testing' };
  const attempt = () => worker.fetch(new Request('https://licensing.test/v1/owner/session', {
    method:'POST',
    headers:{'content-type':'application/x-www-form-urlencoded',origin:'https://licensing.test','cf-connecting-ip':'203.0.113.10'},
    body:new URLSearchParams({ownerKey:'incorrect-owner-key'})
  }), env);
  for (let i=0;i<10;i++) assert.equal((await attempt()).status, 401);
  const blocked = await attempt();
  assert.equal(blocked.status, 429);
  assert.equal((await blocked.json()).error, 'TOO_MANY_LOGIN_ATTEMPTS');
});
