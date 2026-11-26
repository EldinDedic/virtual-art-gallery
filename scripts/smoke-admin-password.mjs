import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:18086');
assert.equal(app.protocol, 'http:');
assert(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const browser = await chromium.launch({channel: 'msedge', headless: true});
try {
  const page = await browser.newPage();
  const testUser = {username: 'fixture-admin', roles: [{authority: 'ROLE_ADMIN'}]};
  const oldPassword = 'fixture-admin-old';
  const newPassword = 'fixture-admin-new';
  let changed = false;
  let profileReadsAfterChange = 0;
  await page.addInitScript(() => sessionStorage.setItem('vag-token', 'fixture-admin-session'));
  await page.route('**/api/**', async route => {
    const path = new URL(route.request().url()).pathname;
    if (path === '/api/profile/password') {
      const {oldPassword: oldValue, newPassword: newValue} = route.request().postDataJSON();
      assert.equal(newValue, newPassword);
      if (oldValue !== oldPassword) {
        await route.fulfill({status: 400, json: {}});
        return;
      }
      changed = true;
      await route.fulfill({status: 200});
    } else if (path === '/api/profile') {
      if (changed) {
        profileReadsAfterChange++;
        await route.fulfill({status: 401});
        return;
      }
      await route.fulfill({json: {username: testUser.username, email: 'fixture-admin@example.test'}});
    } else if (path === '/api/me') {
      await route.fulfill({json: testUser});
    } else {
      await route.fulfill({json: []});
    }
  });

  await page.goto(new URL('/#/profile', app).href);
  await page.getByRole('button', {name: 'Passwort ändern', exact: true}).click();
  await page.getByLabel('Bisheriges Passwort').fill('fixture-wrong-old');
  await page.getByLabel('Neues Passwort (mindestens 8 Zeichen)').fill(newPassword);
  await page.getByLabel('Passwort wiederholen').fill(newPassword);
  await page.getByRole('button', {name: 'Speichern', exact: true}).click();
  await page.getByRole('alert').filter({hasText: /Passwort|Änderung fehlgeschlagen/}).waitFor();
  assert.equal(await page.evaluate(() => sessionStorage.getItem('vag-token')), 'fixture-admin-session');

  await page.getByLabel('Bisheriges Passwort').fill(oldPassword);
  await page.getByRole('button', {name: 'Speichern', exact: true}).click();
  await page.waitForURL('**/#/login');
  assert.equal(changed, true);
  assert.equal(profileReadsAfterChange, 0, 'Nach Erfolg darf die alte Sitzung kein Profil mehr laden.');
  assert.equal(await page.evaluate(() => sessionStorage.getItem('vag-token')), null);
  assert.match(await page.getByRole('status').textContent(), /Passwort wurde geändert/);
  console.log('Edge: Fehlerpfad bleibt im Profil, nach Erfolg folgt die Anmeldung mit Bestätigung.');
} finally {
  await browser.close();
}
