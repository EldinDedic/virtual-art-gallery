// Nur gegen die eigene, lokale Beispielumgebung ausführen.
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';

const env = Object.fromEntries(readFileSync(new URL('../.env', import.meta.url), 'utf8')
  .split(/\r?\n/).filter(line => /^[A-Z_]+=/.test(line))
  .map(line => [line.slice(0, line.indexOf('=')), line.slice(line.indexOf('=') + 1)]));
assert.ok(env.VAG_SAMPLE_DATA === 'true', 'Lokale Beispielkonfiguration fehlt');
const port = process.env.VAG_WEB_PORT || '2026';
assert.match(port, /^\d{1,5}$/);
const base = new URL('http://127.0.0.1:' + port);

async function request(path, status = 200, options = {}) {
  const url = new URL(path, base);
  assert.equal(url.origin, base.origin);
  const response = await fetch(url, {...options, redirect:'error', signal: AbortSignal.timeout(30000)});
  assert.equal(response.status, status, url.pathname + ' antwortet mit HTTP ' + response.status);
  return response;
}

await request('/api/public/ready', 204);
const policy = await (await request('/api/public/access-policy')).json();
assert.deepEqual(Object.keys(policy).sort(), ['accounts', 'registrationAllowed']);
assert.ok(policy.accounts.length === 2);
assert.ok(policy.accounts.every(a => Object.keys(a).sort().join() === 'role,username'));
assert.ok(policy.accounts.map(a => a.role).sort().join() === 'Customer,Employee');
const works = await (await request('/api/public/artworks')).json();
assert.equal(works.length, 6);
assert.equal((await (await request('/api/public/artists')).json()).length, 2);
for (const work of works) {
  for (const url of [work.imageDtoList.imageUrl, work.imageDtoList.thumbnailUrl]) {
    const response = await request(url);
    assert.ok(response.headers.get('content-type')?.startsWith('image/'));
    assert.ok((await response.arrayBuffer()).byteLength > 1000);
  }
}
for (const path of ['/assets/vag/artwork-room.jpg','/assets/vag/artwork-detail-book.webp',
  '/assets/vag/home-gallery-globe-960.webp','/assets/vag/VAG_FAVICON.svg']) {
  assert.ok((await request(path)).headers.get('content-type')?.startsWith('image/'));
}
for (const [role,key] of [['ADMIN','ADMIN_PASSWORD'], ['CUSTOMER','VAG_DEMO_CUSTOMER_PASSWORD'],
                           ['EMPLOYEE','VAG_DEMO_EMPLOYEE_PASSWORD']]) {
  assert.ok(env[key], 'Lokale Konfiguration unvollständig');
  const login = await request('/api/public/login', 200, {method: 'POST',
    headers: {'Content-Type':'application/json'},
    body: JSON.stringify({username:role.toLowerCase(),password:env[key]})});
  const session = await login.json();
  const headers = {Authorization:'Bearer ' + session.token};
  try {
    assert.ok(session.roles.some(r => r.authority === 'ROLE_' + role));
    if (role !== 'ADMIN') await request('/api/admin/accounts', 403, {headers});
  } finally {
    const logout = await fetch(new URL('/api/logout', base), {method:'POST',headers,redirect:'error'});
    assert.ok(logout.ok);
  }
}
console.log('Beispielstart geprüft. Sechs Werke, zwölf Bildaufrufe, zwei Ateliers, drei Rollen und Admin-Zugriffsschutz.');
