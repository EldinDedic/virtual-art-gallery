import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:18086');
assert.equal(app.protocol, 'http:');
assert(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const accounts = [
  {id: 1, roles: ['CUSTOMER'], unlocked: false, profile: {
    username: 'test-customer', email: 'customer@example.test', firstname: 'Test', lastname: 'Customer'
  }},
  {id: 2, roles: ['EMPLOYEE'], unlocked: true, profile: {
    username: 'test-employee', email: 'employee@example.test', firstname: 'Test', lastname: 'Employee'
  }},
  {id: 3, roles: ['ADMIN'], unlocked: true, profile: {
    username: 'test-other-admin', email: 'other-admin@example.test'
  }},
  {id: 4, roles: ['ADMIN'], unlocked: true, profile: {
    username: 'fixture-admin', email: 'admin@example.test'
  }}
];
const ownAccount = accounts[3];
const browser = await chromium.launch({channel: 'msedge', headless: true});
try {
  const page = await browser.newPage({locale: 'de-AT'});
  const pageErrors = [];
  const writes = [];
  let listReads = 0;
  let expectedToken = 'fixture-admin-session';
  page.on('pageerror', error => pageErrors.push(error));
  await page.addInitScript(() => sessionStorage.setItem('vag-token', 'fixture-admin-session'));
  await page.route('**/api/**', async route => {
    const request = route.request();
    const {pathname} = new URL(request.url());
    if (pathname === '/api/me') {
      await route.fulfill({json: {username: ownAccount.profile.username, roles: [{authority: 'ROLE_ADMIN'}]}});
      return;
    }
    if (!pathname.startsWith('/api/admin/accounts')) {
      await route.fulfill({json: []});
      return;
    }
    if (request.headers().authorization !== `Bearer ${expectedToken}`) {
      await route.fulfill({status: 401});
      return;
    }
    if (pathname === '/api/admin/accounts') {
      listReads++;
      await route.fulfill({
        json: accounts.map(({id, roles, unlocked, profile}) => ({
          id, roles, unlocked, username: profile.username, email: profile.email
        }))
      });
      return;
    }
    const account = accounts.find(({id}) => pathname === `/api/admin/accounts/${id}`);
    if (!account) {
      await route.fulfill({status: 404});
      return;
    }
    if (request.method() === 'GET') {
      await route.fulfill({json: account.profile});
      return;
    }
    const edited = request.postDataJSON();
    writes.push({id: account.id, profile: edited});
    if (edited.username === 'taken') {
      await route.fulfill({status: 409});
      return;
    }
    const headers = {};
    if (account === ownAccount && account.profile.username !== edited.username) {
      expectedToken = 'fixture-admin-renamed-session';
      headers['X-VAG-Session-Token'] = expectedToken;
    }
    account.profile = edited;
    await route.fulfill({json: edited, headers});
  });

  const listHeading = page.getByRole('heading', {name: 'Kontoverwaltung', exact: true});
  const editHeading = page.getByRole('heading', {name: 'Konto bearbeiten', exact: true});
  const rows = page.locator('main tbody tr');
  const row = name => rows.filter({has: page.getByText(name, {exact: true})});
  const field = label => page.locator('main form').getByLabel(label, {exact: true});
  const save = page.getByRole('button', {name: 'Speichern', exact: true});
  const cancel = page.getByRole('button', {name: 'Abbrechen', exact: true});
  async function edit(name) {
    await row(name).getByRole('button', {name: 'Bearbeiten', exact: true}).click();
    await editHeading.waitFor();
    assert.equal(await field('Benutzername').inputValue(), name);
  }
  async function expectList(name, expectedReads) {
    await page.waitForURL('**/#/accounts');
    await listHeading.waitFor();
    await row(name).waitFor();
    assert.equal(await rows.count(), accounts.length);
    assert.equal(listReads, expectedReads);
  }

  await page.goto(new URL('/#/accounts', app).href);
  await expectList('test-customer', 1);
  for (const [index, account] of accounts.entries()) {
    const before = account.profile.username;
    const after = `${before}-updated`;
    const readsBefore = listReads;
    const writesBefore = writes.length;
    await edit(before);
    if (account.roles.includes('CUSTOMER')) {
      assert.equal(await field('Geburtsdatum').inputValue(), '');
      assert.equal(await field('Straße').isVisible(), true);
    }
    assert.equal(await field('Vorname').count(), account.roles.includes('ADMIN') ? 0 : 1);
    await field('Benutzername').fill('ignored');
    await cancel.click();
    await expectList(before, readsBefore + 1);
    assert.equal(writes.length, writesBefore);

    await edit(before);
    if (index === 0) {
      await field('Benutzername').fill('taken');
      await save.click();
      await page.getByRole('alert').filter({hasText: 'bereits vergeben'}).waitFor();
      await editHeading.waitFor();
      assert.equal(await field('Benutzername').inputValue(), 'taken');
      assert.equal(listReads, readsBefore + 1);
    }
    await field('Benutzername').fill(after);
    await save.click();
    await expectList(after, readsBefore + 2);
    assert.equal(writes.at(-1).id, account.id);
    await page.getByText('Änderungen gespeichert.', {exact: true}).waitFor();
  }
  assert.equal(await page.evaluate(() => sessionStorage.getItem('vag-token')), expectedToken);
  assert.deepEqual(pageErrors, []);
  console.log('Edge: Kontenliste nach Speichern und Abbrechen für alle Rollen, Fehlerversuch und eigene Umbenennung geprüft.');
} finally {
  await browser.close();
}
