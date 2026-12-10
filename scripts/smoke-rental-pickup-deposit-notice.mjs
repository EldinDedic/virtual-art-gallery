import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:4200');
assert.equal(app.protocol, 'http:');
assert.ok(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const line = {
  artworkId: 7, title: 'Testwerk für Abholung', type: 'RENTING', amount: 150,
  rentFrom: '2026-12-11', rentThrough: '2026-12-13', deliveryOn: '2026-12-10', pickupOn: '2026-12-14',
  depositCharged: true, depositAmount: 125, pickupReportable: true
};
const order = {id: 42, customerId: 22, date: '2026-12-09', status: 'SHIPPED', paymentStatus: 'SIMULATED', total: 150, items: [line]};
const actions = [];
const expiry = '2026-12-18T12:00:00Z';
const browser = await chromium.launch({channel: 'msedge', headless: true});

try {
  async function visit(role, path) {
    const page = await browser.newPage({locale: 'de-AT', viewport: {width: 900, height: 900}});
    await page.clock.install({time: new Date('2026-12-18T11:59:30Z')});
    await page.addInitScript(() => sessionStorage.setItem('vag-token', 'fixture-session'));
    await page.route('**/api/**', async route => {
      const request = route.request();
      const {pathname} = new URL(request.url());
      if (pathname === '/api/me') {
        await route.fulfill({json: {username: 'fixture-' + role, roles: [{authority: 'ROLE_' + role}]}});
      } else if (pathname === '/api/staff/orders' || pathname === '/api/orders') {
        await route.fulfill({json: [order]});
      } else if (pathname.endsWith('/pickup') && request.method() === 'POST') {
        assert.equal(role, 'EMPLOYEE');
        actions.push(pathname);
        line.pickupReportedAt = '2026-12-14T13:00:00Z';
        line.pickupReportable = false;
        await route.fulfill({json: order});
      } else if (pathname.endsWith('/deposit-transfer') && request.method() === 'POST') {
        assert.equal(role, 'ADMIN');
        assert.ok(line.pickupReportedAt);
        actions.push(pathname);
        line.refundInitiatedAt = '2026-12-15T12:00:00Z';
        await route.fulfill({json: order});
      } else if (pathname === '/api/orders/deposit-notices') {
        await route.fulfill({json: line.refundInitiatedAt
          ? [{orderId: order.id, artworkId: line.artworkId, artworkTitle: line.title, amount: 125, expiresAt: expiry}]
          : []});
      } else {
        await route.fulfill({json: []});
      }
    });
    await page.goto(new URL('/#/' + path, app).href);
    return page;
  }

  const history = await visit('CUSTOMER', 'orders');
  await history.getByRole('heading', {name: 'Bestellung #42', exact: true}).waitFor();
  assert.equal(await history.getByText('Lieferung am Donnerstag, 10.12.2026 von 08:00 bis 17:00 Uhr').isVisible(), true);
  assert.equal(await history.getByText('Abholung am Montag, 14.12.2026 von 08:00 bis 17:00 Uhr').isVisible(), true);
  assert.equal(await history.getByText(/muss jemand am Lieferort anwesend sein/).isVisible(), true);
  assert.equal(await history.getByRole('button', {name: /Abholung.*melden|Überweisung.*markieren/}).count(), 0);
  await history.goto(new URL('/#/terms', app).href);
  await history.getByRole('heading', {name: 'Lieferung und Abholung bei Leihen'}).waitFor();
  assert.equal(await history.getByText(/Die Lieferung ist frühestens am Tag nach der Buchung möglich/).isVisible(), true);
  assert.equal(await history.getByText(/Zum jeweiligen Termin muss jemand am Lieferort anwesend sein/).isVisible(), true);

  const employee = await visit('EMPLOYEE', 'staff-orders');
  await employee.getByRole('button', {name: 'Abholung nach Prüfung melden', exact: true}).click();
  await employee.getByText('Abholung nach Prüfung gemeldet.', {exact: true}).waitFor();
  assert.equal(await employee.getByRole('button', {name: /Überweisung.*markieren/}).count(), 0);
  const admin = await visit('ADMIN', 'staff-orders');
  await admin.getByText(/Führe die Überweisung im Onlinebanking aus/).waitFor();
  await admin.getByRole('button', {name: 'Überweisung als veranlasst markieren', exact: true}).click();
  await admin.getByText('Kautionsüberweisung veranlasst.', {exact: true}).waitFor();

  const checkout = await visit('CUSTOMER', 'checkout');
  const notice = checkout.getByText('Die Überweisung der Kaution wurde veranlasst und wird innerhalb der nächsten drei Tage auf deinem Bankkonto wirksam.');
  await notice.waitFor();
  assert.match(await checkout.locator('vag-deposit-notices').innerText(), /Testwerk für Abholung.*125,00/);
  await checkout.clock.fastForward(31_000);
  await notice.waitFor({state: 'detached'});
  assert.deepEqual(actions, ['/api/staff/orders/42/items/7/pickup', '/api/admin/orders/42/items/7/deposit-transfer']);
  console.log('Edge: Termine, Geschäftsbedingungen, Abholung durch Employee, Kennzeichnung durch Admin und Ablauf des Kundenhinweises geprüft.');
} finally {
  await browser.close();
}
