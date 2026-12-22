import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const {chromium} = createRequire(import.meta.url)(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://localhost:2026');
assert.equal(app.protocol, 'http:');
assert(['localhost', '127.0.0.1'].includes(app.hostname));
const browser = await chromium.launch({channel: 'msedge', headless: true});
const order = {id: 14, customerId: 7, status: 'PAID', total: 420, date: '2026-12-21', paymentStatus: 'SIMULATED'};
const purchase = {artworkId: 11, title: 'Winterlicht', type: 'BUYING', amount: 120};
const rental = {artworkId: 12, title: 'Cordoba', type: 'RENTING', amount: 300, depositAmount: 175,
  depositCharged: true, rentFrom: '2026-12-23', rentThrough: '2026-12-27',
  deliveryOn: '2026-12-22', pickupOn: '2026-12-28', continuationAvailable: true};
const qr = (qrPurpose, letter) => ({qrPurpose, qrToken: 'VAG1.' + letter.repeat(43)});
const items = [{...rental, pickupOn:null, scheduledReturnOn:'2026-12-28', ...qr('RENTAL_PICKUP', 'A')}, {...purchase, ...qr('SALE_PICKUP', 'B')}];
const errors = [];
async function open(role, route, handle) {
  const page = await browser.newPage({locale: 'de-AT', viewport: {width: 1000, height: 900}});
  page.setDefaultTimeout(12000);
  page.on('pageerror', e => errors.push(e.message));
  await page.addInitScript(() => sessionStorage.setItem('vag-token', 'fixture-session'));
  await page.route('**/api/**', async r => {
    const path = new URL(r.request().url()).pathname;
    const json = path === '/api/me' ? {username: 'Test', roles: [{authority: 'ROLE_' + role}]} :
      handle(path, r.request()) ?? [];
    await r.fulfill({json});
  });
  await page.goto(new URL('/#/' + route, app).href);
  return page;
}

try {
  let current = {...order, items};
  const customer = await open('CUSTOMER', 'artworks', (path, req) => {
    if (path === '/api/public/artworks') return [{...purchase, price:120, availabilityStatus:'BUYING'}];
    if (path === '/api/orders/checkout') {
      assert.equal(req.postDataJSON().expectedTotal, 120);
      return {outcome:'APPROVED', order:{...order, id:13, total:120, items:[items[1]]}};
    }
    if (path === '/api/orders') return [current];
  });
  await customer.getByRole('button', {name:'Kaufen', exact:true}).click();
  await customer.getByRole('link', {name:'Warenkorb (1)', exact:true}).click();
  await customer.getByRole('button', {name:'Testzahlung ausführen'}).click();
  await customer.getByRole('heading', {name:'Meine Bestellungen'}).waitFor();
  await customer.locator('.checkout-result .customer-card canvas').waitFor();
  await customer.getByRole('button', {name:'Zur Bestellungshistorie'}).click();
  const orderNav = customer.locator('.navbar-links').getByRole('link', {name:'Meine Bestellungen'});
  await orderNav.waitFor();
  assert.equal(await orderNav.getAttribute('href'), '#/orders');
  const cards = customer.locator('.customer-card');
  await cards.nth(1).waitFor();
  await customer.waitForFunction(() => [...document.querySelectorAll('vag-order-qr canvas')].every(c => c.width > 300));
  assert.equal(await cards.count(), 2);
  assert.equal(await cards.first().getByText('Rückgabe am Mo, 28.12.2026 von 08:00 bis 17:00 Uhr').count(), 1);
  assert.equal(await customer.locator('.order-total').count(), 1);
  assert.match(await customer.locator('.order-total').innerText(), /420,00/);
  const pictures = await customer.locator('canvas').evaluateAll(cs => cs.map(c => c.toDataURL()));
  assert.equal(new Set(pictures).size, 2);
  for (const [i, line] of items.entries()) {
    const card = cards.nth(i);
    assert.equal(await card.getByRole('img', {name: 'QR-Code für die Abholung für ' + line.title}).count(), 1);
    assert.equal(await card.locator('.continue-rental').count(), i === 0 ? 1 : 0);
  }
  for (const width of [1280, 800, 390, 320]) {
    await customer.setViewportSize({width, height: 900});
    const layout = await cards.first().evaluate(card => {
      const box = s => card.querySelector(s).getBoundingClientRect();
      return {right: box('canvas').left > box('.order-details').right,
        below: box('canvas').top > box('.order-details').bottom,
        aligned: Math.abs(box('canvas').left - box('.continue-rental').left) < 1,
        fits: document.documentElement.scrollWidth <= innerWidth};
    });
    assert(layout.fits && layout.aligned && (width >= 800 ? layout.right : layout.below), JSON.stringify({width,layout}));
  }
  current = {...order, status:'SHIPPED', items:[{...rental,...qr('RENTAL_RETURN', 'C')}, purchase]};
  await customer.evaluate(() => document.dispatchEvent(new Event('visibilitychange')));
  await customer.getByRole('img', {name:'QR-Code für die Rückgabe für Cordoba'}).waitFor();
  assert.equal(await customer.locator('vag-order-qr').count(), 1);
  await customer.waitForFunction(old => {
    const canvas = document.querySelector('vag-order-qr canvas');
    return canvas.width > 300 && canvas.toDataURL() !== old;
  }, pictures[0]);
  current = {...order, status:'COMPLETED', items:[{...rental, continuationAvailable:false},purchase]};
  await customer.evaluate(() => document.dispatchEvent(new Event('visibilitychange')));
  await customer.locator('vag-order-qr').waitFor({state:'detached'});
  assert.equal(await cards.count(), 2);
  await customer.close();

  const thumbnailUrl = 'data:image/svg+xml,' + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" width="192" height="270"><rect width="192" height="270" fill="#c6a889"/></svg>');
  const staffLine = {...rental, thumbnailUrl, simulationAllowed: true};
  let staffOrder = {...order, total: 300, items: [staffLine]};
  const employee = await open('EMPLOYEE', 'staff-orders', (path, req) => {
    if (path === '/api/staff/orders') return staffOrder.status === 'COMPLETED' ? [] : [staffOrder];
    assert.notEqual(req.method(), 'PATCH');
    const base = '/api/staff/orders/14/items/12/';
    if (path === base + 'simulate') {
      const purpose = req.postDataJSON().purpose;
      assert.equal(purpose, staffOrder.status === 'SHIPPED' ? 'RENTAL_RETURN' : 'RENTAL_PICKUP');
      return {proof: purpose, customerId: 7, username:'fixture-customer', firstname:'Demo', lastname:'Test', birthdate:'1990-05-15',
        orderId:14, title:rental.title, total:300, paymentStatus:'SIMULATED'};
    }
    if (path === base + 'handover') {
      assert.equal(req.postDataJSON().proof, 'RENTAL_PICKUP');
      return staffOrder = {...staffOrder, status:'SHIPPED', items:[{...staffLine, handedOverAt:order.date, pickupReportable:false}]};
    }
    if (path === base + 'pickup') {
      assert.equal(req.postDataJSON().proof, 'RENTAL_RETURN');
      return staffOrder = {...staffOrder, status:'COMPLETED'};
    }
  });
  const button = name => employee.getByRole('button', {name, exact:true});
  const simulate = button('Simulate QR Scan');
  await simulate.waitFor();
  const employeeCard = employee.locator('.staff-card').first();
  assert.equal(await employeeCard.locator('.rental-price-row').count(), 4);
  assert.match(await employeeCard.locator('.rental-prices').innerText(), /300,00/);
  assert.equal(await employeeCard.getByRole('img', {name:'Cordoba'}).count(), 1);
  await employeeCard.locator('.work-preview').evaluate(image => image.decode());
  for (const width of [1280, 840, 390, 320]) {
    await employee.setViewportSize({width,height:900});
    const layout = await employeeCard.evaluate(card => {
      const box = selector => card.querySelector(selector).getBoundingClientRect();
      const info = box('.line-information'), image = box('.work-preview'), scan = box('vag-order-inspection');
      return {right: image.left >= info.right, below: image.top >= info.bottom,
        scanBelow: scan.top >= Math.max(info.bottom, image.bottom),
        scanWidth: Math.abs(scan.width - box('li').width) < 1,
        imageRatio: image.width / image.height,
        fits: document.documentElement.scrollWidth <= innerWidth};
    });
    assert(layout.fits && layout.scanBelow && layout.scanWidth && Math.abs(layout.imageRatio - 192/270) < .02
      && (width >= 840 ? layout.right : layout.below), JSON.stringify({width,layout}));
  }
  await employee.setViewportSize({width:1000,height:900});
  assert.equal(await employee.getByRole('button', {name:/^(Annehmen|Ablehnen|Stornieren)$/}).count(), 0);
  assert(await button('QR-Code scannen').isEnabled());
  assert.equal(await simulate.evaluate(b => getComputedStyle(b).backgroundColor), 'rgb(233, 233, 235)');
  await employee.getByText('Der Scan ist ab dem Abholtermin möglich.').waitFor();
  await simulate.click();
  await employee.getByText('Kundenprofil').waitFor();
  assert.equal(await employee.getByText('fixture-customer', {exact:true}).count(), 1);
  for (const check of await employee.getByRole('checkbox').all()) await check.check();
  assert(await button('Confirm Rental Pickup').isEnabled());
  await button('Erneut scannen').click();
  for (const [name, count] of [['Rental Pickup',7], ['Rental Return',6]]) {
    await simulate.waitFor();
    assert.equal(await employee.getByRole('checkbox').count(), 0);
    assert.equal(await employee.getByText('Kundenprofil').count(), 0);
    await simulate.click();
    await employee.getByText('Kundenprofil').waitFor();
    const confirm = button('Confirm ' + name);
    assert(await confirm.isDisabled());
    const checks = await employee.getByRole('checkbox').all();
    assert.equal(checks.length, count);
    for (const check of checks) await check.check();
    if (name === 'Rental Return') {
      assert(await confirm.isDisabled());
      await employee.getByRole('radio', {name: 'No Damage'}).check();
    }
    await confirm.click();
  }
  await employee.getByText('Keine offenen Vorgänge.').waitFor();
  await employee.close();
  const pickupTime = '2026-12-22T09:30:00Z';
  const returnTime = '2026-12-28T15:22:00Z';
  const saleTime = '2026-12-21T11:42:00Z';
  const completed = {...order, id:16, status:'COMPLETED', customerFirstname:'Demo', customerLastname:'Kunde', customerUsername:'fixture-customer',
    items:[{...staffLine, pickupOn:null, scheduledReturnOn:'2026-12-28', handedOverAt:pickupTime, pickupReportedAt:returnTime, returnCondition:'NO_DAMAGE'},
      {...purchase, thumbnailUrl, handedOverAt:saleTime}]};
  const admin = await open('ADMIN', 'staff-orders', path => path === '/api/staff/orders' ? [{...order,items:[purchase]}, completed] : []);
  await admin.getByRole('button', {name:'Stornieren'}).waitFor();
  assert.equal(await admin.getByRole('button', {name:/^(Annehmen|Ablehnen)$/}).count(), 0);
  assert.equal(await admin.getByRole('button', {name:'Stornieren'}).count(), 1);
  const completedCard = admin.locator('.staff-card').filter({has:admin.getByRole('heading', {name:'Bestellung #16',exact:true})});
  await completedCard.waitFor();
  assert.match(await completedCard.locator('.order-customer').innerText(), /Demo Kunde/);
  assert.match(await completedCard.locator('.order-customer').innerText(), /Benutzername: fixture-customer/);
  assert.equal(await admin.locator('.staff-card').first().locator(':scope > strong').count(), 0);
  assert.equal(await completedCard.locator(':scope > strong').count(), 1);
  assert.equal(await completedCard.locator('.rental-price-row').count(), 4);
  assert.equal(await completedCard.locator('.work-preview').count(), 2);
  assert.equal(await completedCard.getByText('Abholung am Di, 22.12.2026 von 08:00 bis 17:00 Uhr').count(), 1);
  assert.equal(await completedCard.getByText('Rückgabe am Mo, 28.12.2026 von 08:00 bis 17:00 Uhr').count(), 1);
  for (const [timestamp, label] of [[pickupTime,'Rental Pickup'],[returnTime,'Rental Return'],[saleTime,'Sale Pickup']]) {
    const time = completedCard.locator('time[datetime="' + timestamp + '"]');
    assert.equal(await time.count(), 1);
    assert.match(await time.locator('..').innerText(), new RegExp(label + ' bestätigt am'));
  }
  assert.equal(await admin.locator('vag-order-inspection').count(), 0);
  for (const width of [840, 390, 320]) {
    await admin.setViewportSize({width,height:900});
    assert.equal(await admin.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true, 'Admin overflow at ' + width);
  }
  await admin.close();

  // Die ursprüngliche Abholung und die spätere Rückgabe gehören zu verschiedenen Bestellungen.
  const original = {...order, status:'PROCESSION', items:[{...staffLine, pickupOn:null, scheduledReturnOn:'2026-12-28'}]};
  const extension = {...order, id:15, items:[{...staffLine, rentalContinuation:true, deliveryOn:null, simulationAllowed:false}]};
  const extended = await open('EMPLOYEE', 'staff-orders', (path, req) => {
    if (path === '/api/staff/orders') return [extension, original];
    if (path.endsWith('/simulate')) {
      assert.equal(req.postDataJSON().purpose, 'RENTAL_PICKUP');
      return {proof:'fixture', customerId:7, firstname:'Demo', lastname:'Test', orderId:14,
        title:rental.title, total:300, paymentStatus:'SIMULATED'};
    }
    if (path.endsWith('/handover')) {
      original.status = 'SHIPPED';
      original.items[0].handedOverAt = order.date;
      extension.items[0].simulationAllowed = true;
      return original;
    }
  });
  const pickup = extended.getByRole('region', {name:'Rental Pickup'});
  const nextReturn = extended.getByRole('region', {name:'Rental Return'});
  await pickup.waitFor();
  assert.equal(await extended.getByText('Rückgabe am Mo, 28.12.2026 von 08:00 bis 17:00 Uhr').count(), 2);
  assert.equal(await nextReturn.locator('.simulate').count(), 0);
  await pickup.locator('.simulate').click();
  await pickup.getByText('Kundenprofil').waitFor();
  for (const check of await pickup.getByRole('checkbox').all()) await check.check();
  await pickup.getByRole('button', {name:'Confirm Rental Pickup'}).click();
  await nextReturn.locator('.simulate:enabled').waitFor();
  assert.equal(await extended.getByText('Rückgabe am Mo, 28.12.2026 von 08:00 bis 17:00 Uhr').count(), 1);
  assert.equal(await nextReturn.getByRole('checkbox').count(), 0);
  assert.deepEqual(errors, []);
  console.log('Edge: Einzelkarten bei 320–1280 px, vorzeitige Simulation, Profil, neue Prüfung bei Rückgabe und Abschluss geprüft.');
} finally {
  await browser.close();
}
