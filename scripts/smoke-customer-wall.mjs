import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert.ok(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const works = [
  {artworkId: 1, title: 'Querformat', size: '60 × 120 cm'},
  {artworkId: 2, title: 'Hochformat', size: '90 × 40 cm'}
].map(item => ({...item, availabilityStatus: 'BOTH', imageDtoList: {imageUrl: '/assets/vag/default_artwork.png'}}));
const walls = new Map();
const browser = await chromium.launch({channel: 'msedge', headless: true});

async function open(account, artworkId, width) {
  const page = await browser.newPage({locale: 'de-AT', viewport: {width, height: 900}});
  page.setDefaultTimeout(10000);
  await page.addInitScript(name => {
    sessionStorage.setItem('vag-token', name);
    navigator.mediaDevices.getUserMedia = async () => {
      const canvas = document.createElement('canvas');
      canvas.width = 640;
      canvas.height = 480;
      const ctx = canvas.getContext('2d');
      const stream = canvas.captureStream(10);
      window.fixtureCamera = stream;
      setTimeout(() => {
        ctx.fillStyle = '#d6cbbb';
        ctx.fillRect(0, 0, canvas.width, canvas.height);
      }, 100);
      return stream;
    };
  }, account);
  await page.route('**/api/**', async route => {
    const request = route.request();
    const path = new URL(request.url()).pathname;
    if (path === '/api/me') return route.fulfill({json: {username: account, roles: [{authority: 'ROLE_CUSTOMER'}]}});
    if (path === '/api/public/artworks') return route.fulfill({json: works});
    if (path.endsWith('/details') || path.endsWith('/artwork-bookings')) return route.fulfill({json: {}});
    if (path !== '/api/customer/wall') return route.fulfill({json: []});
    assert.equal(request.headers().authorization, 'Bearer ' + account);
    if (request.method() === 'PUT') {
      const form = await new Response(request.postDataBuffer(), {
        headers: {'Content-Type': request.headers()['content-type']}
      }).formData();
      const photo = form.get('photo');
      walls.set(account, {
        body: photo ? Buffer.from(await photo.arrayBuffer()) : walls.get(account).body,
        contentType: photo?.type ?? walls.get(account).contentType,
        headers: {'X-Wall-Height-Cm': form.get('heightCm'), 'X-Wall-Width-Cm': form.get('widthCm')}
      });
    } else if (request.method() === 'DELETE') {
      walls.delete(account);
    } else if (walls.has(account)) {
      return route.fulfill(walls.get(account));
    }
    return route.fulfill({status: 204});
  });
  await page.goto(new URL('/#/artworks', app).href);
  await page.locator('.navbar-username').waitFor();
  const card = page.locator(`[data-artwork-id="${artworkId}"] .image-button`);
  await card.locator('img').evaluate(img => img.decode());
  const bounds = await card.locator('img').boundingBox();
  await card.click();
  await page.getByRole('button', {name: 'Vorheriges Bild', exact: true}).click();
  const wall = page.locator('vag-customer-wall');
  await wall.getByRole('button', {name: 'Bild hochladen', exact: true}).waitFor();
  const preview = wall.locator('.wall-preview');
  assert.equal(await preview.evaluate(el => getComputedStyle(el).backgroundColor), 'rgba(0, 0, 0, 0)');
  const buttons = await wall.locator('.wall-actions').first().locator('button').evaluateAll(
    list => list.map(el => el.getBoundingClientRect().top));
  assert.equal(buttons[0], buttons[1]);
  return {page, wall, bounds};
}

async function checkPlacement({wall, bounds}, width, height) {
  const frame = wall.locator('.artwork-room-frame');
  await frame.waitFor();
  await frame.evaluate(image => image.decode());
  await wall.locator('.wall-photo > img').evaluate(image => image.decode());
  await wall.evaluate(element => new Promise(resolve => requestAnimationFrame(() => resolve())));
  assert.ok(await wall.evaluate(el => el.scrollHeight <= el.clientHeight + 2), 'Referenzformular zu hoch');
  const ratio = await frame.evaluate((image, card) => {
    const box = image.parentElement.getBoundingClientRect();
    const frame = image.getBoundingClientRect();
    if (Math.abs(frame.width / frame.height - card.width / card.height) > .01 ||
        Math.abs(Math.max(frame.width / box.width, frame.height / box.height) - 1) > .01 ||
        Math.abs(frame.x + frame.width / 2 - box.x - box.width / 2) > 1 ||
        Math.abs(frame.y + frame.height / 2 - box.y - box.height / 2) > 1) {
      throw Error('Galerierahmen oder Zentrierung abweichend: ' + JSON.stringify({frame,card,box}));
    }
    const photo = image.closest('.wall-photo').getBoundingClientRect();
    return [box.width / photo.width, box.height / photo.height,
      (box.x + box.width / 2 - photo.x) / photo.width, (box.y + box.height / 2 - photo.y) / photo.height];
  }, bounds);
  for (const [index, expected] of [width, height, .5, .5].entries()) {
    assert.ok(Math.abs(ratio[index] - expected) < .003, `Position ${index}: ${ratio[index]}, erwartet ${expected}`);
  }
}

try {
  const first = await open('fixture-one', 1, 1200);
  const wall = first.wall;
  const size = wall.locator('vag-artwork-size-input');
  const save = wall.getByRole('button', {name: 'Referenz speichern'});
  const photo = await first.page.request.get(new URL('/assets/vag/artwork-room.jpg', app).href);
  await wall.locator('input[type="file"]').setInputFiles({
    name: 'wand.jpg', mimeType: 'image/jpeg', buffer: await photo.body()
  });
  await size.getByLabel('Höhe', {exact: true}).fill('240');
  await size.getByLabel('Breite', {exact: true}).fill('360');
  await checkPlacement(first, 1 / 3, 1 / 4);
  await save.click();
  await wall.getByText('Ihre Referenz ist im Kundenkonto gespeichert.').waitFor();
  await first.page.close();

  const second = await open('fixture-one', 2, 390);
  await checkPlacement(second, 40 / 360, 90 / 240);
  assert.equal(await second.wall.getByLabel('Höhe', {exact: true}).inputValue(), '240');
  assert.equal(await second.wall.getByLabel('Breite', {exact: true}).inputValue(), '360');
  await second.page.evaluate(() => {
    const simulatedCamera = navigator.mediaDevices.getUserMedia;
    window.attempts = [];
    navigator.mediaDevices.getUserMedia = async options => {
      window.attempts.push(options);
      if (window.attempts.length === 1) throw new DOMException('', 'OverconstrainedError');
      return simulatedCamera(options);
    };
  });
  await second.wall.getByRole('button', {name: 'Foto aufnehmen'}).click();
  await second.wall.getByRole('button', {name: 'Snapshot erstellen'}).click();
  assert.deepEqual(await second.page.evaluate(() => window.attempts[1]), {video: true, audio: false});
  await second.page.waitForFunction(() => window.fixtureCamera.getTracks().every(t => t.readyState === 'ended'));
  await second.wall.getByRole('button', {name: 'Referenz speichern'}).click();
  await second.wall.getByText('Ihre Referenz ist im Kundenkonto gespeichert.').waitFor();
  assert.equal(walls.get('fixture-one').contentType, 'image/jpeg');
  await second.page.close();

  const other = await open('fixture-two', 1, 900);
  assert.equal(await other.wall.locator('.wall-photo').count(), 0);
  for (const [name, message, attempts] of [
    ['NotAllowedError', 'Kamerazugriff blockiert', 1],
    ['NotFoundError', 'Keine Kamera gefunden', 2],
    ['NotReadableError', 'andere Kamera-Apps', 2]
  ]) {
    await other.page.evaluate(error => {
      window.calls = 0;
      navigator.mediaDevices.getUserMedia = async () => {
        window.calls++;
        throw new DOMException('', error);
      };
    }, name);
    await other.wall.getByRole('button', {name: 'Foto aufnehmen'}).click();
    await other.wall.getByRole('alert').filter({hasText: message}).waitFor();
    assert.equal(await other.page.evaluate(() => window.calls), attempts);
  }
  await other.page.close();
  const last = await open('fixture-one', 1, 1200);
  await checkPlacement(last, 1 / 3, 1 / 4);
  last.page.once('dialog', dialog => dialog.accept());
  await last.wall.getByRole('button', {name: 'Referenz löschen'}).click();
  await last.wall.getByText('Ihre Referenz wurde gelöscht.').waitFor();
  assert.equal(walls.size, 0);
  assert.equal(await last.wall.locator('.wall-photo').count(), 0);
  await last.page.close();
  console.log('Edge: Upload, Übernahme auf anderen Geräten, Kamerafoto, Sichtschutz und Löschen geprüft.');
} finally {
  await browser.close();
}
