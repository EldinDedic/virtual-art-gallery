import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert.ok(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));
const role = process.argv[3] ?? 'CUSTOMER';
assert.ok(['CUSTOMER', 'EMPLOYEE', 'ADMIN'].includes(role));
const customer = role === 'CUSTOMER';
const admin = role === 'ADMIN';
const roleLabel = customer ? 'Customer' : admin ? 'Admin' : 'Employee';

let profile = {
  username: `fixture-${role.toLowerCase()}`, registrationNumber: `${role[0]}-FIXTURE`,
  email: 'profile.for.narrow.screens@example.test',
  ...(!admin ? {firstname: 'Max', lastname: 'Mustermann', phoneNumber: '+43 660 1234567'} : {}),
  ...(customer ? {birthdate: '1990-05-15', street: 'Musterstraße', houseNumber: '12', zipCode: 1010,
    city: 'Wien', country: 'Österreich'} : {})
};
const originalEmail = profile.email;
let profileReads = 0;
let failNextRead = false;
let releaseFirstRead;
const firstRead = new Promise(resolve => releaseFirstRead = resolve);
let releaseSave;
const delayedSave = new Promise(resolve => releaseSave = resolve);
const writes = [];
const passwordWrites = [];
const browser = await chromium.launch({channel: 'msedge', headless: true});

try {
  const page = await browser.newPage({locale: 'de-AT', viewport: {width: 1000, height: 900}});
  const pageErrors = [];
  page.on('pageerror', error => pageErrors.push(error));
  await page.addInitScript(() => sessionStorage.setItem('vag-token', 'fixture-customer-session'));
  await page.route('**/api/**', async route => {
    const request = route.request();
    const {pathname} = new URL(request.url());
    if (pathname === '/api/me') {
      await route.fulfill({json: {username: profile.username, roles: [{authority: `ROLE_${role}`}]}});
    } else if (pathname === '/api/profile' && request.method() === 'GET') {
      profileReads++;
      if (profileReads === 1) await firstRead;
      if (failNextRead) {
        failNextRead = false;
        await route.fulfill({status: 503});
      } else {
        await route.fulfill({json: profile});
      }
    } else if (pathname === '/api/profile' && request.method() === 'PUT') {
      const submitted = request.postDataJSON();
      writes.push(submitted);
      if (submitted.email === 'taken@example.test') {
        await route.fulfill({status: 409});
      } else {
        await delayedSave;
        profile = {...profile, ...submitted, ...(!admin ? {firstname: submitted.firstname.trim()} : {})};
        await route.fulfill({json: profile});
      }
    } else if (pathname === '/api/profile/password') {
      passwordWrites.push(request.postDataJSON());
      await route.fulfill({status: 200});
    } else {
      await route.fulfill({json: []});
    }
  });

  const overview = page.getByRole('article', {name: 'Profilübersicht'});
  const area = page.locator('main');
  const form = area.locator('form');
  const edit = overview.getByRole('button', {name: 'Daten ändern', exact: true});
  const password = overview.getByRole('button', {name: 'Passwort ändern', exact: true});
  const field = label => form.getByLabel(label, {exact: true});
  const save = form.getByRole('button', {name: 'Speichern', exact: true});
  const cancel = form.getByRole('button', {name: 'Abbrechen', exact: true});
  const value = label => overview.locator('dl > div').filter({has: page.getByText(label, {exact: true})}).locator('dd');

  async function openFromMenu() {
    if (customer) await page.locator('summary[aria-label="Konto"]').click();
    else await page.getByRole('link', {name: 'Dashboard', exact: true}).click();
    await page.getByRole('link', {name: 'Mein Profil', exact: true}).click();
    await page.getByRole('heading', {name: 'Mein Profil', exact: true}).waitFor();
  }

  async function expectOverview() {
    await overview.waitFor();
    assert.equal(await form.count(), 0);
    assert.equal(await area.locator('input').count(), 0);
    assert.equal(await edit.isVisible(), true);
    assert.equal(await password.isVisible(), true);
    assert.equal(await page.getByRole('heading', {name: 'Mein Profil', exact: true}).isVisible(), true);
  }

  async function openEditor() {
    await edit.click();
    await page.getByRole('heading', {name: 'Profildaten ändern', exact: true}).waitFor();
    assert.equal(await overview.count(), 0);
    assert.equal(await field('E-Mail').inputValue(), profile.email);
    if (admin) {
      assert.equal(await field('Vorname').count(), 0);
      assert.equal(await field('Nachname').count(), 0);
      assert.equal(await field('Telefon').count(), 0);
    } else {
      assert.equal(await field('Vorname').inputValue(), profile.firstname);
    }
    if (customer) {
      assert.equal(await field('Geburtsdatum').inputValue(), profile.birthdate);
      assert.equal(await field('Straße').inputValue(), profile.street);
      assert.equal(await field('Hausnummer').inputValue(), profile.houseNumber);
    } else {
      for (const label of ['Geburtsdatum', 'Straße', 'Hausnummer', 'Postleitzahl', 'Ort', 'Land']) {
        assert.equal(await field(label).count(), 0);
      }
    }
    assert.equal(await field('Benutzername').count(), 0);
    assert.equal(await form.getByRole('button', {name: 'Passwort ändern'}).count(), 0);
  }

  await page.goto(new URL('/#/artworks', app).href);
  await openFromMenu();
  await area.getByText('Profil wird geladen …', {exact: true}).waitFor();
  assert.equal(await form.count(), 0);
  assert.equal(await overview.count(), 0);
  releaseFirstRead();
  await expectOverview();
  assert.equal(await overview.getByText(profile.registrationNumber, {exact: true}).isVisible(), true);
  assert.equal(await overview.getByText(profile.username, {exact: true}).isVisible(), true);
  assert.equal(await overview.getByText(roleLabel, {exact: true}).isVisible(), true);
  assert.equal(await value('E-Mail-Adresse').textContent(), originalEmail);
  if (admin) {
    for (const label of ['Vorname', 'Nachname', 'Telefonnummer']) assert.equal(await value(label).count(), 0);
  } else {
    assert.equal(await value('Vorname').textContent(), 'Max');
    assert.equal(await value('Nachname').textContent(), 'Mustermann');
    assert.equal(await value('Telefonnummer').textContent(), '+43 660 1234567');
  }
  if (customer) {
    assert.equal(await value('Geburtsdatum').textContent(), '15.05.1990');
    assert.equal(await value('Straße und Hausnummer').textContent(), 'Musterstraße 12');
    assert.equal(await value('Postleitzahl').textContent(), '1010');
    assert.equal(await value('Ort').textContent(), 'Wien');
    assert.equal(await value('Land').textContent(), 'Österreich');
  } else {
    assert.equal(await value('Geburtsdatum').count(), 0);
    assert.equal(await overview.getByRole('heading', {name: 'Adresse', exact: true}).count(), 0);
  }

  for (const width of [1000, 480, 320]) {
    await page.setViewportSize({width, height: 900});
    const layout = await overview.evaluate(card => {
      const bounds = card.getBoundingClientRect();
      const rows = [...card.querySelectorAll('dl > div')].map(row => {
        const label = row.querySelector('dt').getBoundingClientRect();
        const value = row.querySelector('dd').getBoundingClientRect();
        return {labelLeft: label.left, labelBottom: label.bottom, valueLeft: value.left, valueTop: value.top,
          valueRight: value.right};
      });
      const actions = card.querySelector('.profile-actions').getBoundingClientRect();
      return {right: bounds.right, rows, actionsTop: actions.top, addressBottom: card.querySelector('section:last-of-type').getBoundingClientRect().bottom,
        cardScroll: card.scrollWidth, cardWidth: card.clientWidth};
    });
    assert.ok(layout.right <= width);
    assert.ok(layout.cardScroll <= layout.cardWidth + 1);
    assert.ok(layout.actionsTop >= layout.addressBottom);
    for (const row of layout.rows) {
      assert.ok(row.valueRight <= layout.right);
      if (width > 480) assert.ok(row.valueLeft > row.labelLeft);
      else assert.ok(row.valueTop >= row.labelBottom && Math.abs(row.valueLeft - row.labelLeft) < 1);
    }
  }
  await page.setViewportSize({width: 1000, height: 900});

  await openEditor();
  const primaryField = admin ? 'E-Mail' : 'Vorname';
  const primaryLabel = admin ? 'E-Mail-Adresse' : 'Vorname';
  const editedEmail = 'updated-admin@example.test';
  const savedPrimary = admin ? editedEmail : 'Erika';
  await field(primaryField).fill(admin ? 'unsaved@example.test' : 'Nicht speichern');
  await cancel.click();
  await expectOverview();
  assert.equal(await value(primaryLabel).textContent(), admin ? originalEmail : 'Max');
  assert.equal(writes.length, 0);
  assert.equal(profileReads, 1);

  await openEditor();
  await field(primaryField).clear();
  assert.equal(await save.isDisabled(), true);
  if (!admin) await field('Vorname').fill('  Erika  ');
  await field('E-Mail').fill('taken@example.test');
  await save.click();
  await area.getByRole('alert').filter({hasText: 'bereits vergeben'}).waitFor();
  assert.equal(await field(primaryField).inputValue(), admin ? 'taken@example.test' : '  Erika  ');
  assert.equal(await overview.count(), 0);

  await field('E-Mail').fill(admin ? editedEmail : originalEmail);
  if (!admin) await field(customer ? 'Ort' : 'Telefon').fill(customer ? 'Graz' : '+43 660 7654321');
  await save.click();
  await page.waitForFunction(() => document.querySelector('main form button[type="button"]')?.disabled);
  assert.equal(await field(primaryField).isDisabled(), true);
  assert.equal(await cancel.isDisabled(), true);
  assert.equal(await overview.count(), 0);
  releaseSave();
  await expectOverview();
  assert.equal(await value(primaryLabel).textContent(), savedPrimary);
  if (!admin) assert.equal(await value(customer ? 'Ort' : 'Telefonnummer').textContent(), customer ? 'Graz' : '+43 660 7654321');
  assert.equal(await area.getByRole('status').textContent(), 'Änderungen gespeichert.');
  assert.equal(writes.length, 2);
  assert.equal(profileReads, 1);
  assert.equal(writes.at(-1).username, profile.username);
  assert.equal(writes.at(-1).registrationNumber, profile.registrationNumber);

  await openEditor();
  await field(primaryField).fill(admin ? 'unsaved@example.test' : 'Ungespeichert');
  await page.goto(new URL('/#/artworks', app).href);
  await openFromMenu();
  await expectOverview();
  assert.equal(await value(primaryLabel).textContent(), savedPrimary);
  assert.equal(writes.length, 2);
  assert.equal(profileReads, 2);

  await password.click();
  await page.getByRole('heading', {name: 'Passwort ändern', exact: true}).waitFor();
  assert.equal(await field('Bisheriges Passwort').isVisible(), true);
  assert.equal(await field('Neues Passwort (mindestens 8 Zeichen)').isVisible(), true);
  await cancel.click();
  await expectOverview();
  assert.equal(passwordWrites.length, 0);
  assert.equal(profileReads, 3);

  if (!admin) profile = {...profile, phoneNumber: null, ...(customer ? {street: null, houseNumber: null, zipCode: null} : {})};
  failNextRead = true;
  await page.goto(new URL('/#/artworks', app).href);
  await openFromMenu();
  await area.getByRole('alert').filter({hasText: 'Profil konnte nicht geladen werden.'}).waitFor();
  assert.equal(await overview.count(), 0);
  assert.equal(await form.count(), 0);
  await area.getByRole('button', {name: 'Erneut laden'}).click();
  await expectOverview();
  if (admin) assert.equal(await value('Telefonnummer').count(), 0);
  else assert.equal(await value('Telefonnummer').textContent(), '—');
  if (customer) {
    assert.equal(await value('Straße und Hausnummer').textContent(), '—');
    assert.equal(await value('Postleitzahl').textContent(), '—');
  } else {
    assert.equal(await value('Straße und Hausnummer').count(), 0);
    assert.equal(await value('Postleitzahl').count(), 0);
    await password.click();
    await field('Bisheriges Passwort').fill('fixture-old-password');
    await field('Neues Passwort (mindestens 8 Zeichen)').fill('fixture-new-password');
    await field('Passwort wiederholen').fill('fixture-new-password');
    await save.click();
    await page.waitForURL('**/#/login');
    assert.deepEqual(passwordWrites, [{oldPassword: 'fixture-old-password', newPassword: 'fixture-new-password'}]);
  }
  assert.equal(writes.length, 2);
  assert.deepEqual(pageErrors, []);
  console.log(`Edge: ${role}-Profilübersicht, Bearbeitung, Abbrechen, Lade- und Fehlerpfade, Passwortnavigation und responsive Darstellung geprüft.`);
} finally {
  releaseFirstRead();
  releaseSave();
  await browser.close();
}
