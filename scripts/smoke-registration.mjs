import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {setTimeout} from 'node:timers/promises';

const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
const mailpit = new URL(process.argv[3] ?? 'http://127.0.0.1:26026');
for (const origin of [app, mailpit]) {
  assert.equal(origin.protocol, 'http:');
  assert(['127.0.0.1', 'localhost', '[::1]'].includes(origin.hostname));
}

const username = 'activation-fixture-' + randomUUID();
const password = randomUUID();
const email = username + '@example.test';

async function post(path, payload) {
  try {
    return await fetch(new URL(path, app), {
      method: 'POST',
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify(payload),
      signal: AbortSignal.timeout(60_000),
    });
  } catch (error) {
    throw new Error('Anfrage fehlgeschlagen: ' + path, {cause: error});
  }
}

const registration = {
  username, password, email, privacyAcknowledged: true,
  firstname: 'Demo', lastname: 'Fixture', birthdate: '1990-01-01', phoneNumber: '+431234567',
  street: 'Beispielgasse', houseNumber: '1', zipCode: 1010, city: 'Wien', country: 'Österreich',
};
const policy = await fetch(new URL('/api/public/access-policy', app)).then(response => response.json());
if (!policy.registrationAllowed) {
  assert.equal((await post('/api/public/register', registration)).status, 409);
  assert.equal((await post('/api/public/login', {username,password})).status, 401);
  console.log('Demo-Kontolimit erreicht. Registrierung wird abgewiesen.');
  process.exit(0);
}
assert.equal((await post('/api/public/register', registration)).status, 200);
assert.equal((await post('/api/public/register', registration)).status, 409);
assert.equal((await post('/api/public/login', {username, password})).status, 401);

const search = new URL('/api/v1/search', mailpit);
search.searchParams.set('query', 'to:' + email);
let messageId;
for (let attempt = 0; attempt < 60 && !messageId; attempt++) {
  const response = await fetch(search, {signal: AbortSignal.timeout(15_000)});
  assert.equal(response.status, 200);
  const result = await response.json();
  messageId = result.messages?.find(message => message.Subject === 'VAG-Konto bestätigen')?.ID;
  if (!messageId) await setTimeout(500);
}
assert(messageId, 'Die synthetische Bestätigung ist in Mailpit nicht angekommen.');
const response = await fetch(new URL('/api/v1/message/' + messageId, mailpit));
assert.equal(response.status, 200);
const {Text: body} = await response.json();
const link = body.match(/http:\/\/(?:127\.0\.0\.1|localhost):\d+\/#\/activate\/[A-Za-z0-9_-]{43}/)?.[0];
assert(link, 'Mailpit-Nachricht enthält keinen lokalen Bestätigungslink.');
const token = new URL(link).hash.split('/').at(-1);
assert.equal((await post('/api/public/activate', {token})).status, 200);
assert.equal((await post('/api/public/activate', {token})).status, 400);
const login = await post('/api/public/login', {username, password});
assert.equal(login.status, 200);
const session = await login.json();
assert(session.token);
const logout = await fetch(new URL('/api/logout', app), {
  method:'POST', headers:{Authorization:'Bearer ' + session.token},
});
assert(logout.ok);
const revoked = await fetch(new URL('/api/me', app), {headers:{Authorization:'Bearer ' + session.token}});
assert.equal(revoked.status, 401);
console.log('Mailpit, Kontoaktivierung, Login und Token-Widerruf geprüft.');
