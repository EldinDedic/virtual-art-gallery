import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const accounts = [
  {id: 1, roles: ['CUSTOMER'], unlocked: false, profile: {
    username: 'test-customer', email: 'customer@example.test', firstname: 'Test', lastname: 'Customer'
  }},
  {id: 2, roles: ['EMPLOYEE'], unlocked: true, profile: {
    username: 'test-employee', email: 'employee@example.test', firstname: 'Test', lastname: 'Employee', phoneNumber: '123'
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
  const deletions = [];
  let listReads = 0;
  let expectedToken = 'fixture-admin-session';
  page.on('pageerror', error => pageErrors.push(error));
  await page.addInitScript(() => sessionStorage.setItem('vag-token', 'fixture-admin-session'));
  await page.route('**/api/**', async route => {
    const request = route.request();
    const {pathname, searchParams} = new URL(request.url());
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
    if (request.method() === 'DELETE') {
      deletions.push({id: account.id, deleteOrders: searchParams.get('deleteOrders')});
      accounts.splice(accounts.indexOf(account), 1);
      await route.fulfill({status: 200});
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
  const form = page.locator('main form');
  const field = label => form.getByLabel(label, {exact: true});
  const save = form.getByRole('button', {name: 'Speichern', exact: true});
  const cancel = form.getByRole('button', {name: 'Abbrechen', exact: true});
  const requiredMessage = form.getByText('Bitte füllen Sie alle Pflichtfelder aus.', {exact: true});
  const redFields = form.locator('input[aria-invalid="true"]');
  async function edit(name) {
    await row(name).getByRole('button', {name: 'Bearbeiten', exact: true}).click();
    await editHeading.waitFor();
    assert.equal(await field('Benutzername').inputValue(), name);
    assert.equal(await requiredMessage.count(), 0);
    assert.equal(await redFields.count(), 0);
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
    const completion = account.roles.includes('CUSTOMER') ? {
      Geburtsdatum: '1990-01-01', Telefon: '+431234567', Straße: 'Teststraße',
      Hausnummer: '1', Postleitzahl: '1010', Ort: 'Wien', Land: 'Österreich'
    } : account.roles.includes('EMPLOYEE') ? {Telefon: '123'} : {};
    assert.equal(await form.locator('input[required]').count(), account.roles.includes('CUSTOMER') ? 11
      : account.roles.includes('EMPLOYEE') ? 5 : 2);
    await field('Benutzername').clear();
    if ('Telefon' in completion) await field('Telefon').fill(' \u00a0 ');
    assert.equal(await save.isEnabled(), true);
    assert.equal(await requiredMessage.count(), 0);
    await save.click();
    await requiredMessage.waitFor();
    assert.equal(writes.length, writesBefore);
    assert.equal(listReads, readsBefore + 1);
    assert.equal(await field('E-Mail').inputValue(), account.profile.email);
    assert.equal(await requiredMessage.evaluate(element => getComputedStyle(element).color), 'rgb(183, 28, 28)');
    assert.equal(await requiredMessage.evaluate(element => element.previousElementSibling.textContent.trim()), 'Abbrechen');
    assert.equal(await redFields.count(), 1 + Object.keys(completion).length);
    for (const label of ['Benutzername', ...Object.keys(completion)]) {
      assert.equal(await field(label).getAttribute('aria-invalid'), 'true');
      assert.equal(await field(label).evaluate(input => getComputedStyle(input).borderTopColor), 'rgb(198, 40, 40)');
    }

    await field('Benutzername').fill(before);
    assert.equal(await field('Benutzername').getAttribute('aria-invalid'), null);
    for (const [label, value] of Object.entries(completion)) {
      assert.equal(await requiredMessage.isVisible(), true);
      await field(label).fill(value);
      assert.equal(await field(label).getAttribute('aria-invalid'), null);
    }
    assert.equal(await redFields.count(), 0);
    assert.equal(await requiredMessage.count(), 0);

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
    assert.equal(await page.locator('.navbar-username').textContent(), ownAccount.profile.username);
    await page.getByText('Änderungen gespeichert.', {exact: true}).waitFor();
  }
  assert.equal(await row(ownAccount.profile.username).getByRole('button', {name: 'Löschen'}).isDisabled(), true);
  const customerName = accounts[0].profile.username;
  const deleteCustomer = row(customerName).getByRole('button', {name: 'Löschen'});
  const dismiss = page.waitForEvent('dialog').then(async dialog => {
    const message = dialog.message();
    await dialog.dismiss();
    assert(message.includes(customerName) && message.includes('Konten mit Bestellungen bleiben erhalten'));
  });
  await Promise.all([deleteCustomer.click(), dismiss]);
  assert.deepEqual(deletions, []);
  await Promise.all([deleteCustomer.click(), page.waitForEvent('dialog').then(dialog => dialog.accept())]);
  await row(customerName).waitFor({state: 'detached'});
  assert.deepEqual(deletions, [{id: 1, deleteOrders: null}]);
  assert.equal(await page.evaluate(() => sessionStorage.getItem('vag-token')), expectedToken);
  assert.deepEqual(pageErrors, []);
  console.log('Edge: Bearbeitung, geschütztes eigenes Admin-Konto und explizite Löschbestätigung geprüft.');
} finally {
  await browser.close();
}
