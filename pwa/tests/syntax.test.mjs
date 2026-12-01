import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';

test('PWA inline JavaScript and runtime config parse successfully', () => {
  const html = fs.readFileSync(new URL('../index.html', import.meta.url), 'utf8');
  const scripts = [...html.matchAll(/<script(?:\\s[^>]*)?>([\\s\\S]*?)<\\/script>/gi)]
    .map(match => match[1].trim())
    .filter(Boolean);
  assert.ok(scripts.length > 0, 'expected at least one inline script');
  scripts.forEach((source, index) => {
    assert.doesNotThrow(() => new vm.Script(source, { filename: 'pwa-inline-' + index + '.js' }));
  });
  const config = fs.readFileSync(new URL('../config.js', import.meta.url), 'utf8');
  assert.doesNotThrow(() => new vm.Script(config, { filename: 'pwa-config.js' }));
});
