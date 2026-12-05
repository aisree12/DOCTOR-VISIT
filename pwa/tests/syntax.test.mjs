import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';

test('PWA inline JavaScript and runtime config parse successfully and reflect DOCTOR APPOINTMENT identity', () => {
  const html = fs.readFileSync(new URL('../index.html', import.meta.url), 'utf8');
  assert.ok(html.includes('DOCTOR APPOINTMENT'), 'expected DOCTOR APPOINTMENT branding in PWA HTML');
  assert.ok(!html.includes('id="windowSelect"'), 'patient arrival window selector must be removed');
  assert.ok(html.includes("new URLSearchParams(location.search).get('api')"), 'clinic PWA links must select the hospital-owned Worker');
  assert.ok(html.includes("url.searchParams.delete('owner')"), 'clinic QR links must not carry the owner-only mode');
  assert.ok(html.includes("'doctor_appointments_offline_drafts:' + API_PARTITION"), 'patient offline drafts must be isolated by hospital Worker');
  assert.ok(html.includes("'doctor_appointments_staff_session:' + API_PARTITION"), 'clinic sessions must be isolated by hospital Worker');
  assert.ok(html.includes('This clinic’s trial has ended.'), 'patient booking must explain expired clinic licences');
  assert.ok(html.includes('The clinic licence could not be verified.'), 'patient booking must explain temporary licence verification failures');
  assert.ok(html.includes('const payload = {\n        hospitalId,'), 'patient booking payload must identify the clinic for server-side licence enforcement');
  assert.ok(
    html.includes('ನಿಮ್ಮ ಸರದಿ ಬರಲಿದೆ, ಸಿದ್ಧರಾಗಿ ಇರಿ. ದಯವಿಟ್ಟು ವೈದ್ಯರ ಕೊಠಡಿಯ ಹತ್ತಿರ ಕಾಯಿರಿ.'),
    'expected exact Kannada queue alert message in PWA'
  );
  const scripts = [...html.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/gi)]
    .map(match => match[1].trim())
    .filter(Boolean);
  assert.ok(scripts.length > 0, 'expected at least one inline script');
  scripts.forEach((source, index) => {
    assert.doesNotThrow(() => new vm.Script(source, { filename: 'pwa-inline-' + index + '.js' }));
  });
  const config = fs.readFileSync(new URL('../config.js', import.meta.url), 'utf8');
  assert.doesNotThrow(() => new vm.Script(config, { filename: 'pwa-config.js' }));
  const ownerHtml = fs.readFileSync(new URL('../owner.html', import.meta.url), 'utf8');
  const ownerScripts = [...ownerHtml.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/gi)]
    .map(match => match[1].trim())
    .filter(Boolean);
  ownerScripts.forEach((source, index) => {
    assert.doesNotThrow(() => new vm.Script(source, { filename: 'pwa-owner-inline-' + index + '.js' }));
  });
  assert.ok(ownerHtml.includes("new URLSearchParams(location.search).get('api')"), 'owner invitation tool must target the selected hospital Worker');
  const manifest = JSON.parse(fs.readFileSync(new URL('../manifest.webmanifest', import.meta.url), 'utf8'));
  assert.equal(manifest.name, 'DOCTOR APPOINTMENT');
  assert.ok(manifest.icons.some(icon => icon.src === '/icons/doctor-visit.svg'));
  const icon = fs.readFileSync(new URL('../icons/doctor-visit.svg', import.meta.url), 'utf8');
  assert.match(icon, /<svg[\s>]/);
});
