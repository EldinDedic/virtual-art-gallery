import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const today = '2026-12-14';
const yesterday = '2026-12-11';
const tomorrow = '2026-12-15';
const rental = (artworkId, title, fields = {}) => ({
  artworkId, title, type: 'RENTING', rentFrom: today, rentThrough: tomorrow, amount: 45,
  deliveryOn: null, pickupOn: null, pickupReportable: false, ...fields
});
const purchase = {artworkId: 5, title: 'Kauf ohne Termin', type: 'BUYING', amount: 125};
const order = (id, status, ...items) => ({id, customerId: id + 100, customerFirstname: 'Max', customerLastname: 'Mustermann', date: yesterday,
  status, paymentStatus: 'SIMULATED', total: items.reduce((sum, item) => sum + item.amount, 0),
  items: items.map(item => ({...item, simulationAllowed: true, handoverReportable: ['PAID', 'PROCESSION'].includes(status) && !item.rentalContinuation
    && (item.type === 'BUYING' || (item.deliveryOn && item.deliveryOn <= today))}))});
let orders = [
  order(101, 'PROCESSION', rental(1, 'Erste Leihe', {deliveryOn: today, pickupOn: tomorrow}), rental(2, 'Zweite Leihe', {deliveryOn: today, pickupOn: tomorrow})),
  order(102, 'PAID', rental(3, 'Heute abholen', {deliveryOn: today})),
  order(103, 'PROCESSION', rental(4, 'Abholung verpasst', {deliveryOn: yesterday})),
  order(104, 'PROCESSION', rental(14, 'Abholung morgen', {deliveryOn: tomorrow})),
  order(105, 'PROCESSION', purchase),
  order(106, 'PROCESSION', rental(6, 'Anschlussrückgabe', {rentalContinuation: true, pickupOn: today, pickupReportable: true})),
  order(107, 'PAID', rental(7, 'Anschlussleihe', {rentalContinuation: true, pickupOn: tomorrow})),
  order(108, 'SHIPPED', rental(8, 'Verspätete Rückgabe', {pickupOn: yesterday, pickupReportable: true})),
  order(109, 'SHIPPED', rental(9, 'Bereits zurückgegeben', {pickupOn: yesterday, pickupReportedAt: '2026-12-11T12:00:00Z'})),
  order(110, 'SHIPPED', rental(10, 'Rückgabe morgen', {pickupOn: tomorrow})),
  order(111, 'CANCELLED', rental(11, 'Storniertes Werk', {deliveryOn: today})),
  order(112, 'PENDING', purchase),
  order(113, 'SHIPPED', rental(13, 'Frühere offene Rückgabe', {pickupOn: today, pickupReportable: true})),
  order(114, 'COMPLETED', purchase),
  order(115, 'PAID', rental(15, 'Miettermin fehlt')),
  order(116, 'SHIPPED', purchase)
];

const open = () => orders.filter(order => ['PENDING', 'PAID', 'PROCESSION', 'SHIPPED'].includes(order.status));
const browser = await chromium.launch({channel: 'msedge', headless: true});
const pageErrors = [];
let fail = false;
let staffReads = 0;
const writes = [];

try {
  async function visit(role, viewport = {width: 1440, height: 900}) {
    const page = await browser.newPage({viewport, locale: 'de-AT', timezoneId: 'America/New_York'});
    page.on('pageerror', error => pageErrors.push(error.message));
    await page.clock.setFixedTime(new Date('2026-12-13T23:30:00Z'));
    if (role) await page.addInitScript(() => sessionStorage.setItem('vag-token', 'fixture-session'));
    await page.route('**/api/**', async route => {
      const request = route.request();
      const {pathname} = new URL(request.url());
      if (pathname === '/api/me') return route.fulfill({json: {username: 'Testkonto', roles: [{authority: `ROLE_${role}`}]}});
      if (pathname === '/api/staff/orders') {
        assert.equal(role, 'EMPLOYEE');
        staffReads++;
        return fail ? route.fulfill({status: 500}) : route.fulfill({json: open()});
      }
      if (pathname.endsWith('/simulate')) {
        const purpose = pathname.includes('/105/') ? 'SALE_PICKUP' : pathname.includes('/108/') ? 'RENTAL_RETURN' : 'RENTAL_PICKUP';
        assert.deepEqual(request.postDataJSON(), {purpose});
        return route.fulfill({json: {proof: 'demo-proof', firstname: 'Max', lastname: 'Mustermann',
          customerId: 201, birthdate: '1990-05-15', orderId: 101, title: 'Testwerk', total: 45, paymentStatus: 'SIMULATED'}});
      }
      const handover = pathname.match(/^\/api\/staff\/orders\/(101|105)\/items\/(\d+)\/handover$/);
      if (request.method() === 'POST' && handover) {
        const index = orders.findIndex(item => item.id === Number(handover[1]));
        const artworkId = Number(handover[2]);
        const current = orders[index];
        const expected = current.id === 101 ? ['IDENTITY', 'ORDER', 'PAYMENT', 'DEPOSIT', 'ARTWORK', 'CONDITION', 'RELEASE']
          : ['IDENTITY', 'PAYMENT', 'ARTWORK', 'CONDITION', 'RELEASE'];
        assert.deepEqual(request.postDataJSON(), {proof: 'demo-proof', checks: expected});
        writes.push(pathname);
        const items = current.items.map(item => item.artworkId === artworkId ? {...item,
          handoverReportable: false, handedOverAt: '2026-12-14T08:30:00Z'} : item);
        orders[index] = {...current, status: current.id === 105 ? 'COMPLETED' : items.every(item => item.handedOverAt) ? 'SHIPPED' : 'PROCESSION', items};
        return route.fulfill({json: orders[index]});
      }
      if (request.method() === 'POST' && pathname === '/api/staff/orders/108/items/8/pickup') {
        assert.deepEqual(request.postDataJSON(), {proof: 'demo-proof', checks: ['IDENTITY', 'ORDER', 'ARTWORK', 'CONDITION', 'COMPARISON', 'DOCUMENTATION'],
          condition: 'MINOR_DAMAGE', notes: 'Kratzer am Rahmen'});
        writes.push(pathname);
        const index = orders.findIndex(item => item.id === 108);
        const current = orders[index];
        orders[index] = {...current, status: 'COMPLETED', items: current.items.map(item => ({...item, pickupReportable: false,
          pickupReportedAt: '2026-12-14T08:30:00Z', returnCondition: 'MINOR_DAMAGE', returnNotes: 'Kratzer am Rahmen'}))};
        return route.fulfill({json: orders[index]});
      }
      assert.equal(request.method(), 'GET');
      return route.fulfill({json: []});
    });
    await page.goto(new URL('/#/dashboard', app).href);
    return page;
  }

  const page = await visit('EMPLOYEE');
  const dashboard = page.locator('vag-employee-dashboard');
  const next = dashboard.getByRole('region', {name: 'Nächste Übergabe'});
  const section = name => dashboard.getByRole('region', {name, exact: true});
  const checkCount = async (name, count) => {
    const card = section(name);
    await card.locator(`.task-count[aria-label="${count} offene Aufgaben"]`).waitFor();
    assert.equal(await card.locator('.task-row').count(), count);
  };
  await next.getByText('Bestellung #101', {exact: false}).waitFor();
  await dashboard.getByText('Montag, 14. Dezember 2026', {exact: true}).waitFor();
  await checkCount('Heute zur Abholung', 2);
  await checkCount('Offene Übergaben', 6);
  await checkCount('Leihen mit Rückgabe', 3);
  await checkCount('Klärungsfälle', 3);
  assert.equal(await section('Heute zur Abholung').getByText('Erste Leihe (Leihe) · Zweite Leihe (Leihe)', {exact: true}).count(), 1);
  await section('Offene Übergaben').getByText('Kauf ohne Termin (Kauf)', {exact: true}).waitFor();
  assert.equal(await section('Offene Übergaben').getByText('Anschlussleihe (Leihe)', {exact:true}).count(), 0);
  assert.equal(await dashboard.getByText(/Annahme ausstehend/).count(), 0);
  await section('Leihen mit Rückgabe').getByText('Verspätete Rückgabe (Leihe)', {exact: true}).waitFor();
  await section('Klärungsfälle').getByText('Abholtermin verstrichen', {exact: true}).waitFor();
  assert.deepEqual(writes, []);
  for (const width of [1440, 900, 390, 320]) {
    await page.setViewportSize({width, height: 900});
    assert(await dashboard.evaluate(el => el.scrollWidth <= el.clientWidth), `Dashboard overflow at ${width}px`);
  }
  await page.setViewportSize({width: 1440, height: 900});
  assert(await section('Offene Übergaben').locator('.task-list').evaluate(el => el.scrollHeight > el.clientHeight));
  assert(await section('Leihen mit Rückgabe').getByRole('heading').evaluate(el => el.getBoundingClientRect().top < window.innerHeight));
  if (process.env.VAG_DASHBOARD_SCREENSHOT) {
    await page.screenshot({path: process.env.VAG_DASHBOARD_SCREENSHOT, fullPage: true});
  }

  await next.getByRole('link', {name: 'Übergabe starten'}).click();
  await page.waitForURL('**/#/staff-orders?order=101');
  await page.getByRole('heading', {name: 'Bestellung #101', exact: true}).waitFor();
  assert.equal(await page.locator('article.order').count(), 1);
  assert.equal(await page.getByText('Mustermann', {exact: true}).count(), 0);
  assert.deepEqual(writes, []);
  await page.reload();
  await page.getByRole('heading', {name: 'Bestellung #101', exact: true}).waitFor();
  assert.equal(await page.locator('article.order').count(), 1);
  for (let remaining = 2; remaining > 0; remaining--) {
    const inspection = page.getByRole('region', {name: 'Rental Pickup', exact: true}).first();
    assert.equal(await inspection.getByRole('checkbox').count(), 0);
    await inspection.getByRole('button', {name: 'Simulate QR Scan'}).click();
    await inspection.getByText('Mustermann', {exact: true}).waitFor();
    await inspection.getByText('15.05.1990').waitFor();
    const button = inspection.getByRole('button', {name: 'Confirm Rental Pickup'});
    await button.waitFor();
    assert.equal(await button.isDisabled(), true);
    for (const check of await inspection.getByRole('checkbox').all()) await check.check();
    assert.equal(await button.isEnabled(), true);
    await button.click();
    // Abgeholte Werke wechseln zur eigenen Rückgabe mit neuen, noch leeren Prüfpunkten.
    await page.getByRole('region', {name:'Rental Pickup', exact:true}).nth(remaining - 1).waitFor({state:'detached'});
    const returns = page.getByRole('region', {name:'Rental Return', exact:true});
    assert.equal(await returns.count(), 3 - remaining);
    assert.equal(await returns.getByRole('checkbox').count(), 0);
    assert.equal(await returns.getByRole('button', {name:'Simulate QR Scan'}).count(), 3 - remaining);
  }
  await page.locator('.order-summary').filter({hasText: 'Abgeholt'}).waitFor();
  await page.getByRole('link', {name: 'Zurück zum Dashboard'}).click();
  await next.getByText('Bestellung #102', {exact: false}).waitFor();
  await checkCount('Heute zur Abholung', 1);
  await checkCount('Offene Übergaben', 5);

  const returnRow = section('Leihen mit Rückgabe').locator('.task-row').filter({hasText: 'Verspätete Rückgabe'});
  await returnRow.getByRole('link', {name: 'Rückgabe bearbeiten'}).click();
  await page.getByRole('heading', {name: 'Bestellung #108', exact: true}).waitFor();
  const rentalReturn = page.getByRole('region', {name: 'Rental Return', exact: true});
  await rentalReturn.getByRole('button', {name: 'Simulate QR Scan'}).click();
  const confirmReturn = rentalReturn.getByRole('button', {name: 'Confirm Rental Return'});
  await confirmReturn.waitFor();
  assert.equal(await confirmReturn.isDisabled(), true);
  for (const check of await rentalReturn.getByRole('checkbox').all()) await check.check();
  assert.equal(await confirmReturn.isDisabled(), true);
  await rentalReturn.getByRole('radio', {name: 'Minor Damage'}).check();
  await rentalReturn.getByLabel('Bemerkungen (optional)').fill('Kratzer am Rahmen');
  assert.equal(await confirmReturn.isEnabled(), true);
  await confirmReturn.click();
  await page.getByText('Bestellung #108 ist abgeschlossen.').waitFor();
  await page.getByRole('link', {name: 'Alle offenen Vorgänge', exact: true}).click();
  await page.getByRole('heading', {name: 'Bestellung #101', exact: true}).waitFor();
  assert.equal(await page.locator('article.order').count(), open().length - 2);
  assert.equal(await page.getByRole('button', {name:/^(Annehmen|Ablehnen|Stornieren)$/}).count(), 0);
  assert.equal(await page.getByText(/zuerst die Bestellung annehmen/).count(), 0);
  const filters = page.getByRole('group', {name: 'Offene Vorgänge filtern'});
  await filters.getByRole('button', {name: 'Kauf – Abholung'}).click();
  await page.getByRole('heading', {name: 'Bestellung #105'}).waitFor();
  assert.equal(await page.getByRole('heading', {name: 'Bestellung #101'}).count(), 0);
  await filters.getByRole('button', {name: 'Leihe – Rückgabe'}).click();
  await page.getByRole('heading', {name: 'Bestellung #101'}).waitFor();
  await filters.getByRole('button', {name: 'Leihe – Abholung'}).click();
  await page.getByRole('heading', {name: 'Bestellung #102'}).waitFor();
  assert.equal(await page.getByRole('heading', {name: 'Bestellung #101'}).count(), 0);
  await filters.getByRole('button', {name: 'Alle', exact: true}).click();
  assert.equal(await page.getByRole('heading', {name: 'Bestellung #108'}).count(), 0);
  await page.getByRole('link', {name: 'Dashboard', exact: true}).click();
  await checkCount('Leihen mit Rückgabe', 2);
  await checkCount('Klärungsfälle', 3);
  assert.equal(await section('Klärungsfälle').getByText(/Minor Damage/).count(), 0);
  await section('Offene Übergaben').locator('.task-row').filter({hasText: 'Kauf ohne Termin'}).getByRole('link', {name: 'Bestellung öffnen'}).click();
  const sale = page.getByRole('region', {name: 'Sale Pickup', exact: true});
  await sale.getByRole('button', {name: 'Simulate QR Scan'}).click();
  const confirmSale = sale.getByRole('button', {name: 'Confirm Sale Pickup'});
  await confirmSale.waitFor();
  assert.equal(await confirmSale.isDisabled(), true);
  for (const check of await sale.getByRole('checkbox').all()) await check.check();
  await confirmSale.click();
  await page.getByText('Bestellung #105 ist abgeschlossen.').waitFor();
  await page.getByRole('link', {name: 'Zurück zum Dashboard'}).click();
  await checkCount('Offene Übergaben', 4);
  await section('Klärungsfälle').locator('.task-row').filter({hasText: 'Miettermin fehlt'}).getByRole('link', {name: 'Fall prüfen'}).click();
  await page.getByRole('heading', {name: 'Bestellung #115', exact: true}).waitFor();
  assert.deepEqual(writes, ['/api/staff/orders/101/items/1/handover', '/api/staff/orders/101/items/2/handover',
    '/api/staff/orders/108/items/8/pickup', '/api/staff/orders/105/items/5/handover']);
  await page.getByRole('link', {name: 'Zurück zum Dashboard'}).click();
  await next.getByText('Bestellung #102', {exact: false}).waitFor();

  fail = true;
  await dashboard.getByRole('button', {name: 'Aktualisieren'}).click();
  await dashboard.getByRole('alert').waitFor();
  assert.equal(await dashboard.locator('.task-card').count(), 0);
  fail = false;
  orders = [];
  await dashboard.getByRole('button', {name: 'Aktualisieren'}).click();
  await next.getByText('Keine weitere Abholung mit Termin geplant.').waitFor();
  for (const name of ['Heute zur Abholung', 'Offene Übergaben', 'Leihen mit Rückgabe', 'Klärungsfälle']) await checkCount(name, 0);
  await page.goto(new URL('/#/staff-orders?order=9999', app).href);
  await page.getByText('Die ausgewählte Bestellung ist nicht verfügbar.').waitFor();
  await page.close();

  const readsBeforeRoles = staffReads;
  const admin = await visit('ADMIN');
  await admin.getByRole('link', {name: 'Kunstwerke verwalten', exact: true}).waitFor();
  assert.equal(await admin.locator('vag-employee-dashboard').count(), 0);
  await admin.close();
  const customer = await visit('CUSTOMER');
  await customer.waitForURL('**/#/artworks');
  assert.equal(await customer.locator('vag-employee-dashboard').count(), 0);
  await customer.close();
  const guest = await visit(null);
  await guest.waitForURL('**/#/login');
  assert.equal(await guest.locator('vag-employee-dashboard').count(), 0);
  await guest.close();
  assert.equal(staffReads, readsBeforeRoles);
  assert.deepEqual(pageErrors, []);
  console.log('Employee dashboard: task counts, Vienna date, direct order navigation, updates, retry, roles and responsive layout passed.');
} finally {
  await browser.close();
}
