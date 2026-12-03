import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:18086');
assert.equal(app.protocol, 'http:');
assert(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const accounts = [
  {id: 1, username: 'test-customer', roles: ['CUSTOMER'], unlocked: true, activationPending: false},
  {id: 2, username: 'test-employee', roles: ['EMPLOYEE'], unlocked: true, activationPending: false},
  {id: 3, username: 'test-other-admin', roles: ['ADMIN'], unlocked: true, activationPending: false},
  {id: 4, username: 'fixture-admin', roles: ['ADMIN'], unlocked: true, activationPending: false},
  {id: 5, username: 'test-locked', roles: ['EMPLOYEE'], unlocked: false, activationPending: false},
  {id: 6, username: 'test-pending', roles: ['CUSTOMER'], unlocked: true, activationPending: true}
].map(account => ({...account, email: `${account.username}@example.test`}));

const browser = await chromium.launch({channel: 'msedge', headless: true});
try {
  const page = await browser.newPage({locale: 'de-AT'});
  const writes = [];
  const pageErrors = [];
  page.on('pageerror', error => pageErrors.push(error));
  await page.addInitScript(() => sessionStorage.setItem('vag-token', 'fixture-admin-session'));
  await page.route('**/api/**', async route => {
    const request = route.request();
    const {pathname} = new URL(request.url());
    const generate = pathname.match(/^\/api\/admin\/accounts\/(\d+)\/generated-password$/);
    if (generate && request.method() === 'POST') {
      writes.push({id: Number(generate[1]), body: request.postDataJSON()});
      await route.fulfill({status: writes.length === 1 ? 503 : 204});
    } else if (pathname === '/api/me') {
      await route.fulfill({json: {username: 'fixture-admin', roles: [{authority: 'ROLE_ADMIN'}]}});
    } else if (pathname === '/api/admin/accounts') {
      await route.fulfill({json: accounts});
    } else {
      await route.fulfill({json: []});
    }
  });

  await page.goto(new URL('/#/accounts', app).href);
  const row = name => page.locator('main tbody tr').filter({has: page.getByText(name, {exact: true})});
  const button = name => row(name).getByRole('button', {name: 'Kennwort erstellen', exact: true});
  await button('test-customer').waitFor();
  assert.equal(await page.getByRole('button', {name: 'Kennwort erstellen', exact: true}).count(), accounts.length);
  for (const account of accounts) {
    assert.equal(await button(account.username).isEnabled(), account.unlocked && !account.activationPending);
  }
  for (const action of ['Bearbeiten', 'Sperren', 'Löschen', 'Kennwort erstellen']) {
    assert.equal(await row('test-customer').getByRole('button', {name: action, exact: true}).count(), 1);
  }

  async function choose(name, accept) {
    await Promise.all([
      page.waitForEvent('dialog').then(dialog => {
        assert.equal(dialog.type(), 'confirm');
        assert(dialog.message().includes(name));
        if (name === 'fixture-admin') assert(dialog.message().includes('abgemeldet'));
        return accept ? dialog.accept() : dialog.dismiss();
      }),
      button(name).click()
    ]);
  }

  await choose('test-customer', false);
  assert.deepEqual(writes, []);

  await choose('test-customer', true);
  await page.getByRole('alert').filter({hasText: 'Das neue Kennwort konnte nicht gesendet werden.'}).waitFor();
  await choose('test-customer', true);
  const delivered = page.getByRole('status').filter({hasText: 'Das neue Kennwort wurde an die gespeicherte E-Mail-Adresse gesendet.'});
  await delivered.waitFor();
  await choose('test-employee', true);
  await delivered.waitFor();
  await choose('test-other-admin', true);
  await delivered.waitFor();
  await choose('fixture-admin', true);
  await page.waitForURL('**/#/login');
  await page.getByRole('status').filter({hasText: 'Bitte melde dich erneut an.'}).waitFor();
  assert.equal(await page.evaluate(() => sessionStorage.getItem('vag-token')), null);
  assert.deepEqual(writes, [1, 1, 2, 3, 4].map(id => ({id, body: {}})));
  assert.deepEqual(pageErrors, []);
  console.log('Edge: Kennwort-Button je Konto, Berechtigungszustände, Bestätigung, Versandfehler und eigene Abmeldung geprüft.');
} finally {
  await browser.close();
}
