import assert from 'node:assert/strict';
import {createRequire} from 'node:module';
import {randomUUID} from 'node:crypto';

const {chromium} = createRequire(import.meta.url)(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const browser = await chromium.launch({channel: 'msedge', headless: true});
try {
  const page = await browser.newPage({viewport: {width: 390, height: 840}});
  page.setDefaultTimeout(10000);
  const token = randomUUID();
  const password = randomUUID();
  let requests = 0;
  await page.route('**/api/public/employee-activation', async route => {
    const body = route.request().postDataJSON();
    assert(body.token === token && body.password === password);
    requests++;
    await route.fulfill({status: requests === 1 ? 400 : 200, body: ''});
  });
  await page.goto('http://localhost:2026/#/employee-activation/' + token);
  await page.getByRole('heading', {name: 'Mitarbeiterkonto aktivieren'}).waitFor();
  assert(!page.url().includes(token));
  const submit = page.getByRole('button', {name: 'Konto bestätigen und Passwort festlegen'});
  await page.getByLabel('Neues Passwort', {exact:false}).fill(password);
  await page.fill('input[name=confirmation]', randomUUID());
  await submit.click();
  await page.getByText('Die Passwörter stimmen nicht überein.').waitFor();
  assert.equal(requests, 0);
  await page.fill('input[name=confirmation]', password);
  await submit.click();
  await page.getByText(/Der Link ist ungültig/).waitFor();
  await page.getByRole('link', {name: 'Neuen Bestätigungslink anfordern'}).waitFor();
  await submit.click();
  await page.getByText(/Dein Konto ist aktiviert/).waitFor();
  await page.locator('#vag-sign-in').waitFor();
  assert.equal(requests, 2);
  console.log('Edge: Passwortvergleich, ungültige Einladung und Weiterleitung zum Login geprüft.');
} finally {
  await browser.close();
}
