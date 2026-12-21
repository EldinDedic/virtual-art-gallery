import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert(['127.0.0.1', 'localhost'].includes(app.hostname));
const browser = await chromium.launch({channel: 'msedge', headless: true});
const errors = [];
const code = 'VAG1.' + 'A'.repeat(43);
let scanned = 0;
const line = {artworkId: 7, title: 'Testbild', amount: 125, type: 'BUYING'};
const order = {id: 54, status: 'PROCESSION', paymentStatus: 'SIMULATED', total: 125, customerId: 99, date: '2026-12-10'};

async function visit(role, path) {
  const page = await browser.newPage({locale: 'de-AT', viewport: {width: 360, height: 800}});
  page.setDefaultTimeout(10000);
  page.on('pageerror', error => errors.push(error.message));
  await page.addInitScript(() => sessionStorage.setItem('vag-token', 'fixture-session'));
  await page.route('**/api/**', async route => {
    const {pathname} = new URL(route.request().url());
    if (pathname === '/api/me') return route.fulfill({json: {username: 'Demo', roles: [{authority: 'ROLE_' + role}]}});
    if (pathname === '/api/orders') return route.fulfill({json: [{...order, items: [{...line, qrPurpose: 'SALE_PICKUP', qrToken: code}]}]});
    if (pathname === '/api/staff/orders') return route.fulfill({json: [{...order, items: [{...line, handoverReportable: true, simulationAllowed: false}]}]});
    if (pathname === '/api/staff/orders/54/items/7/scan') {
      assert.deepEqual(route.request().postDataJSON(), {purpose: 'SALE_PICKUP', token: code});
      if (++scanned === 1) return route.fulfill({status: 409});
      return route.fulfill({json: {proof: 'fixture-proof', customerId: 99, firstname: 'Demo', lastname: 'Kunde',
        orderId: 54, title: 'Testbild', paymentStatus: 'SIMULATED', total: 125, birthdate: '1990-05-15'}});
    }
    assert.equal(route.request().method(), 'GET');
    return route.fulfill({json: []});
  });
  await page.goto(new URL('/#/' + path, app).href);
  return page;
}

try {
  const customer = await visit('CUSTOMER', 'orders');
  await customer.waitForFunction(() => document.querySelector('vag-order-qr canvas')?.width > 300);
  const image = await customer.locator('vag-order-qr canvas').evaluate(canvas => {
    const visible = document.createElement('canvas');
    visible.width = canvas.clientWidth;
    visible.height = canvas.clientHeight;
    visible.getContext('2d').drawImage(canvas, 0, 0, visible.width, visible.height);
    return visible.toDataURL();
  });
  assert.equal(await customer.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
  const staff = await visit('EMPLOYEE', 'staff-orders');
  const scan = staff.getByRole('button', {name: 'QR-Code scannen'});
  await scan.waitFor();
  assert.equal(await staff.getByText('Simulate QR Scan').count(), 0);
  assert.equal(await staff.getByRole('checkbox').count(), 0);
  await staff.evaluate(async src => {
    const picture = new Image();
    picture.src = src;
    await picture.decode();
    navigator.mediaDevices.getUserMedia = async constraints => {
      if (constraints.audio || constraints.video.facingMode.ideal !== 'environment') throw new Error();
      const canvas = document.createElement('canvas');
      canvas.width = canvas.height = picture.width;
      const stream = canvas.captureStream(10);
      window.testCamera = stream;
      canvas.getContext('2d').drawImage(picture, 0, 0);
      return stream;
    };
  }, image);
  await scan.click();
  await staff.getByText(/Scan fehlgeschlagen/).waitFor();
  assert.equal(await staff.getByRole('checkbox').count(), 0);
  await scan.click();
  await staff.getByText('QR-Code gültig').waitFor();
  assert.equal(await staff.evaluate(() => window.testCamera.getVideoTracks()[0].readyState), 'ended');
  assert.equal(scanned, 2);
  assert.equal(await staff.getByRole('checkbox').count(), 5);
  assert.equal(await staff.getByRole('button', {name: 'Confirm Sale Pickup'}).isDisabled(), true);
  assert.equal(await staff.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true);
  await staff.getByRole('button', {name: 'Erneut scannen'}).click();
  assert.equal(await staff.getByRole('checkbox').count(), 0);
  await staff.evaluate(() => navigator.mediaDevices.getUserMedia = async () => { throw new DOMException('Denied', 'NotAllowedError'); });
  await scan.click();
  await staff.getByText(/Kamera nicht verfügbar/).waitFor();
  await staff.getByRole('button', {name: 'Scanner schließen'}).click();
  await scan.waitFor();
  assert.deepEqual(errors, []);
  console.log('Edge: Customer-QR, Kamerastream, Ablehnung, erneuter Scan, Freigabe und Kamerastopp bei 360 px geprüft.');
} finally {
  await browser.close();
}
