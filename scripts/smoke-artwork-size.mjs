import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert.ok(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const browser = await chromium.launch({channel: 'msedge', headless: true});
try {
  const page = await browser.newPage({locale: 'de-AT', viewport: {width: 880, height: 920}});
  page.setDefaultTimeout(8000);
  const errors = [];
  page.on('pageerror', error => errors.push(error));
  await page.addInitScript(() => sessionStorage.setItem('vag-token', 'fixture-admin-session'));
  const artist = {artistId: 7, fullName: 'Testkünstler'};
  const works = [{
    artworkId: 1, artistId: artist.artistId, title: 'Bestandswerk', size: '35,56 × 25,4 cm',
    availabilityStatus: 'BOTH', price: 75, rentPrice: 3
  }];
  const saved = [];
  await page.route('**/api/**', async route => {
    const request = route.request();
    const path = new URL(request.url()).pathname;
    if (path === '/api/me') {
      return route.fulfill({json: {username: 'fixture-admin', roles: [{authority: 'ROLE_ADMIN'}]}});
    }
    if (path === '/api/public/artists') return route.fulfill({json: [artist]});
    if (path === '/api/public/artworks') return route.fulfill({json: works});
    if (path === '/api/public/access-policy') return route.fulfill({json: {registrationAllowed: true, accounts: []}});
    if (path.endsWith('/details') || path.endsWith('/artwork-bookings')) return route.fulfill({json: {}});
    if (path === '/api/admin/artworks' || path === '/api/admin/artworks/1') {
      const body = new Response(request.postDataBuffer(), {headers: {'Content-Type': request.headers()['content-type']}});
      const form = await body.formData();
      const work = {
        artworkId: request.method() === 'POST' ? 2 : 1,
        artistId: Number(form.get('artistId')), title: form.get('title'), size: form.get('size'),
        price: Number(form.get('price')), rentPrice: Number(form.get('rentPrice')),
        availabilityStatus: form.get('availabilityStatus')
      };
      saved.push({size: work.size, upload: form.get('additionalImages')?.name});
      if (request.method() === 'POST') works.unshift(work);
      else works[1] = work;
      return route.fulfill({json: work});
    }
    return route.fulfill({json: []});
  });
  const button = name => page.getByRole('button', {name, exact: true});
  const card = id => page.locator(`.artwork-card[data-artwork-id="${id}"]`);
  const size = page.locator('vag-artwork-size-input');
  const height = size.getByLabel('Höhe', {exact: true});
  const width = size.getByLabel('Breite', {exact: true});
  const save = button('Speichern');
  await page.goto(new URL('/#/artworks', app).href);
  await card(1).waitFor();
  await button('Kunstwerk anlegen').click();
  await page.locator('select[name="artistId"]').selectOption({label: artist.fullName});
  await page.getByLabel('Titel', {exact: true}).fill('Neues Werk');
  await page.getByLabel('Kaufpreis inkl. UST', {exact: true}).fill('100');
  await page.getByLabel('Täglicher Mietsatz inkl. UST', {exact: true}).fill('5');
  await page.locator('vag-artwork-image-editor input[multiple]').setInputFiles({
    name: 'fixture.png', mimeType: 'image/png',
    buffer: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=', 'base64')
  });
  assert.deepEqual(await size.locator('span').allTextContents(), ['×', 'cm']);
  assert.equal(await save.isDisabled(), true);
  for (const invalid of ['-2', '1e3', '35 cm', '20 × 30', '12,3,4']) {
    await height.fill(invalid);
    assert.equal(await height.inputValue(), '');
  }
  await height.fill('35.56');
  assert.equal(await height.inputValue(), '35,56');
  await width.fill('0,00');
  assert.equal(await save.isDisabled(), true);
  await width.fill('25,4');
  assert.equal(await save.isEnabled(), true);
  await save.click();
  await card(2).waitFor();
  assert.deepEqual(saved, [{size: '35,56 × 25,4 cm', upload: 'fixture.png'}]);
  await card(2).getByRole('button', {name: 'Details ansehen'}).click();
  await button('Nächstes Bild').click();
  const frame = page.locator('.artwork-room-frame');
  await frame.waitFor();
  const ratios = await frame.evaluate(image => {
    const room = image.closest('.room').getBoundingClientRect();
    const box = image.getBoundingClientRect();
    return [box.height / room.height, box.width / room.width];
  });
  assert.ok(Math.abs(ratios[0] - 35.56 * 2.5 / 557) < .002);
  assert.ok(Math.abs(ratios[1] - 25.4 * 2.5 / 784) < .002);
  await button('Schließen').click();
  await card(1).getByRole('button', {name: 'Bearbeiten'}).click();
  await height.waitFor();
  assert.equal(await height.inputValue(), '35,56');
  assert.equal(await width.inputValue(), '25,4');
  await page.setViewportSize({width: 320, height: 800});
  assert.ok(await size.evaluate(el => el.scrollWidth <= el.clientWidth));
  await height.fill('');
  assert.equal(await save.isDisabled(), true);
  await height.fill('60');
  await width.fill('80');
  await save.click();
  await card(1).waitFor();
  assert.equal(saved[1].size, '60 × 80 cm');
  assert.deepEqual(errors, []);
  console.log('Edge: Maßeingabe, Pflichtfelder, Upload, Raumvorschau und Bearbeitung geprüft.');
} finally {
  await browser.close();
}
