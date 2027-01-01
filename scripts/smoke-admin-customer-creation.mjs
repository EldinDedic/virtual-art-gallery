import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const validCustomer = {
  username: 'admin-create-customer-fixture',
  email: 'admin-create-customer@example.test',
  firstname: 'Test',
  lastname: 'Customer',
  birthdate: '2000-02-29',
  phoneNumber: '+431234567',
  street: 'Teststraße',
  houseNumber: '1a',
  zipCode: 1010,
  city: 'Wien',
  country: 'Österreich'
};
const missingMessages = [
  'Bitte geben Sie einen Benutzernamen ein.',
  'Bitte geben Sie eine E-Mail-Adresse ein.',
  'Bitte geben Sie einen Vornamen ein.',
  'Bitte geben Sie einen Nachnamen ein.',
  'Bitte geben Sie ein Geburtsdatum ein.',
  'Bitte geben Sie eine Telefonnummer ein.',
  'Bitte geben Sie eine Straße ein.',
  'Bitte geben Sie eine Hausnummer ein.',
  'Bitte geben Sie eine Postleitzahl ein.',
  'Bitte geben Sie einen Ort ein.',
  'Bitte geben Sie ein Land ein.'
];

const browser = await chromium.launch({channel: 'msedge', headless: true});
try {
  const page = await browser.newPage({locale: 'de-AT', viewport: {width: 390, height: 844}});
  const writes = [];
  let capacity = true;
  const pageErrors = [];
  page.on('pageerror', error => pageErrors.push(error));
  await page.addInitScript(() => sessionStorage.setItem('vag-token', 'fixture-admin-session'));
  await page.route('**/api/**', async route => {
    const request = route.request();
    const url = new URL(request.url());
    if (url.pathname === '/api/public/access-policy') {
      await route.fulfill({json:{registrationAllowed:capacity,accounts:[]}});
    } else if (url.pathname === '/api/me') {
      await route.fulfill({json: {username: 'fixture-admin', roles: [{authority: 'ROLE_ADMIN'}]}});
    } else if (url.pathname === '/api/admin/accounts' && request.method() === 'POST') {
      writes.push({role: url.searchParams.get('role'), customer: request.postDataJSON()});
      await route.fulfill({status: writes.length === 1 ? 409 : 200});
    } else {
      await route.fulfill({json: []});
    }
  });

  await page.goto(new URL('/#/accounts', app).href);
  const openCustomerForm = page.getByRole('button', {name: 'Kunde anlegen', exact: true});
  await openCustomerForm.click();
  const form = page.locator('vag-admin-customer-form form');
  const save = form.getByRole('button', {name: 'Speichern', exact: true});
  const field = key => form.locator(`[name="${key}"]`);
  const invalid = form.locator('input[aria-invalid="true"]');
  const fieldErrors = form.locator('.customer-field-error');
  const requiredError = form.getByText('Bitte füllen Sie alle Pflichtfelder aus.', {exact: true});

  assert.equal(await form.locator('input[required]').count(), 11);
  assert.equal(await form.locator('label').filter({hasText: /\*$/}).count(), 11);
  assert.equal(await fieldErrors.count(), 0);
  assert.equal(await requiredError.count(), 0);
  assert.equal(await save.isEnabled(), true);

  await save.click();
  await requiredError.waitFor();
  await field('username').and(page.locator(':focus')).waitFor();
  const usernameBounds = await field('username').boundingBox();
  assert(usernameBounds.y >= 0 && usernameBounds.y + usernameBounds.height <= 844);
  assert.equal(await invalid.count(), 11);
  assert.deepEqual(await fieldErrors.allTextContents(), missingMessages);
  assert.equal(await field('birthdate').evaluate(input => getComputedStyle(input).borderTopColor), 'rgb(198, 40, 40)');
  assert.equal(await field('birthdate').evaluate(input => input.nextElementSibling.id), 'birthdate-error');
  assert.equal(await field('birthdate').getAttribute('aria-describedby'), 'birthdate-error');
  assert.equal(await requiredError.evaluate(error => error.previousElementSibling.textContent.trim()), 'Abbrechen');
  assert.deepEqual(writes, []);

  for (const [key, value] of Object.entries(validCustomer)) {
    if (key !== 'phoneNumber') await field(key).fill(String(value));
  }
  await save.click();
  await field('phoneNumber').and(page.locator(':focus')).waitFor();
  assert.deepEqual(await fieldErrors.allTextContents(), [missingMessages[5]]);

  await field('city').clear();
  await field('country').clear();
  await save.click();
  assert.deepEqual(await fieldErrors.allTextContents(), [missingMessages[5], missingMessages[9], missingMessages[10]]);
  assert.equal(await field('firstname').inputValue(), validCustomer.firstname);
  await field('city').fill(validCustomer.city);
  await field('country').fill(validCustomer.country);
  await field('phoneNumber').fill(' \u00a0  ');
  await save.click();
  assert.deepEqual(await fieldErrors.allTextContents(), [missingMessages[5]]);
  assert.deepEqual(writes, []);

  await field('phoneNumber').fill(validCustomer.phoneNumber);
  assert.equal(await requiredError.count(), 0);
  assert.equal(await invalid.count(), 0);
  assert.equal(await fieldErrors.count(), 0);

  await field('email').fill('ungueltig');
  await field('birthdate').fill('2999-01-01');
  await field('phoneNumber').fill('abc');
  await field('zipCode').fill('12.5');
  await save.click();
  await field('email').and(page.locator(':focus')).waitFor();
  assert.deepEqual(await fieldErrors.allTextContents(), [
    'Bitte geben Sie eine gültige E-Mail-Adresse ein.',
    'Bitte geben Sie ein gültiges Geburtsdatum in der Vergangenheit ein.',
    'Bitte geben Sie eine gültige Telefonnummer ein.',
    'Bitte geben Sie eine gültige Postleitzahl ein.'
  ]);
  assert.equal(await requiredError.count(), 0);
  assert.deepEqual(writes, []);
  await field('email').fill(validCustomer.email);
  await field('birthdate').fill(validCustomer.birthdate);
  await field('phoneNumber').fill(validCustomer.phoneNumber);
  await field('zipCode').fill(String(validCustomer.zipCode));

  await save.click();
  await page.getByText('Das Demo-Limit von 10 Konten ist erreicht.', {exact: true}).waitFor();
  assert.equal(await field('phoneNumber').inputValue(), validCustomer.phoneNumber);
  assert.equal(await field('birthdate').inputValue(), validCustomer.birthdate);
  await save.click();
  await openCustomerForm.waitFor();
  assert.deepEqual(writes, Array(2).fill({role: 'CUSTOMER', customer: validCustomer}));
  assert.deepEqual(pageErrors, []);

  await openCustomerForm.click();
  assert.equal(await fieldErrors.count(), 0);
  assert.equal(await requiredError.count(), 0);
  capacity = false;
  await page.goto(new URL('/#/accounts', app).href);
  await page.getByText('Demo-Limit von 10 Konten erreicht.', {exact:true}).waitFor();
  for (const label of ['Kunde anlegen','Mitarbeiter anlegen','Administrator anlegen']) {
    assert(await page.getByRole('button',{name:label,exact:true}).isDisabled());
  }
  console.log('Edge: Pflichtfelder, Fokus, Korrekturen, Formaterkennung, Eingabeerhalt und CUSTOMER-Request geprüft.');
} finally {
  await browser.close();
}
