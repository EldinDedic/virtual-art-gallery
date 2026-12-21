import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert.ok(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const line = {
  artworkId: 7, title: 'Testwerk für Rückgabe', type: 'RENTING', amount: 150,
  rentFrom: '2026-12-11', rentThrough: '2026-12-13', deliveryOn: '2026-12-10', pickupOn: '2026-12-14',
  depositCharged: true, depositAmount: 125, pickupReportable: true, simulationAllowed: true
};
const order = {id: 42, customerId: 22, date: '2026-12-09', status: 'SHIPPED', paymentStatus: 'SIMULATED', total: 150, items: [line]};
const singleDay = {...line, artworkId: 8, title: 'Ein Miettag', amount: 200, depositAmount: 175,
  rentFrom: '2026-12-15', rentThrough: '2026-12-15', deliveryOn: '2026-12-14', pickupOn: '2026-12-16', continuationAvailable: true};
const multipleDays = {...singleDay, artworkId: 9, title: 'Zwei Miettage', amount: 225,
  rentThrough: '2026-12-16', pickupOn: '2026-12-17'};
const continuation = {...singleDay, artworkId: 10, title: 'Testwerk in Anschlussleihe', amount: 25,
  deliveryOn: null, rentalContinuation: true, depositCharged: false, continuationAvailable: false};
const legacyRental = {...multipleDays, artworkId: 11, title: 'Ältere Mietbestellung', amount: 50,
  rentFrom: '2026-12-12', rentThrough: '2026-12-13', depositAmount: null, depositCharged: false};
const purchase = {artworkId: 12, title: 'Gekauftes Testwerk', amount: 250, type: 'BUYING'};
const customerOrders = [order, ...[singleDay, multipleDays, continuation, legacyRental, purchase].map((item, index) => ({
  ...order, id: order.id + 1 + index, total: item.amount, items: [item]
}))].reverse();
const otherCustomerOrders = customerOrders.slice(3, 5).map(item => ({...item, id: item.id + 10, customerId: 23}));
const staffOrders = [order, ...[40, 39, 38].map(id => ({...order, id,
  status: id === 40 ? 'PROCESSION' : order.status, total: purchase.amount, items: [{...purchase, handoverReportable: id === 40}]}))];
const actions = [];
const expiry = '2026-12-18T12:00:00Z';
const browser = await chromium.launch({channel: 'msedge', headless: true});

try {
  async function visit(role, path, {orders = customerOrders, username = 'fixture-' + role} = {}) {
    const page = await browser.newPage({locale: 'de-AT', viewport: {width: 900, height: 900}});
    await page.clock.install({time: new Date('2026-12-18T11:59:30Z')});
    await page.addInitScript(() => sessionStorage.setItem('vag-token', 'fixture-session'));
    await page.route('**/api/**', async route => {
      const request = route.request();
      const {pathname} = new URL(request.url());
      if (pathname === '/api/me') {
        await route.fulfill({json: {username, roles: [{authority: 'ROLE_' + role}]}});
      } else if (pathname === '/api/staff/orders') {
        await route.fulfill({json: role === 'EMPLOYEE' ? staffOrders.filter(item => item.status !== 'COMPLETED') : staffOrders});
      } else if (pathname.endsWith('/simulate')) {
        assert.equal(role, 'EMPLOYEE');
        assert.deepEqual(request.postDataJSON(), {purpose: 'RENTAL_RETURN'});
        await route.fulfill({json: {proof: 'demo-proof', firstname: 'Demo', lastname: 'Kunde', customerId: 22,
          orderId: 42, title: line.title, paymentStatus: 'SIMULATED', total: 150}});
      } else if (pathname === '/api/orders') {
        await route.fulfill({json: orders});
      } else if (pathname.endsWith('/pickup') && request.method() === 'POST') {
        assert.equal(role, 'EMPLOYEE');
        assert.deepEqual(request.postDataJSON(), {proof: 'demo-proof', checks: ['IDENTITY', 'ORDER', 'ARTWORK', 'CONDITION', 'COMPARISON', 'DOCUMENTATION'],
          condition: 'MAJOR_DAMAGE', notes: 'Rahmen beschädigt'});
        actions.push(pathname);
        order.status = 'COMPLETED';
        line.pickupReportedAt = '2026-12-14T13:00:00Z';
        line.pickupReportable = false;
        line.returnCondition = 'MAJOR_DAMAGE';
        line.returnNotes = 'Rahmen beschädigt';
        await route.fulfill({json: order});
      } else if (pathname.endsWith('/damage-review') && request.method() === 'POST') {
        assert.equal(role, 'ADMIN');
        actions.push(pathname);
        line.damageReviewedAt = '2026-12-15T11:00:00Z';
        await route.fulfill({json: order});
      } else if (pathname.endsWith('/deposit-transfer') && request.method() === 'POST') {
        assert.equal(role, 'ADMIN');
        assert.ok(line.pickupReportedAt);
        assert.ok(line.damageReviewedAt);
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

  const recentHistory = await visit('CUSTOMER', 'orders');
  const history = await visit('CUSTOMER', 'orders', {orders: otherCustomerOrders, username: 'fixture-other-customer'});
  const orderHeadings = page => page.getByRole('heading', {name: /^Bestellung #/});
  const orderCard = (page, id) => page.locator('article').filter({has: page.getByRole('heading', {name: `Bestellung #${id}`, exact: true})});
  const card = id => orderCard(history, id);
  const recentCard = id => orderCard(recentHistory, id);
  await recentCard(47).waitFor();
  assert.deepEqual(await orderHeadings(recentHistory).allTextContents(), ['Bestellung #47', 'Bestellung #46', 'Bestellung #45', 'Bestellung #44', 'Bestellung #43', 'Bestellung #42']);
  await card(54).waitFor();
  assert.deepEqual(await orderHeadings(history).allTextContents(), ['Bestellung #54', 'Bestellung #53']);
  assert.equal(await card(54).getByText('Abholung am Mo, 14.12.2026 von 08:00 bis 17:00 Uhr', {exact: true}).isVisible(), true);
  assert.equal(await card(54).getByText('Rückgabe am Do, 17.12.2026 von 08:00 bis 17:00 Uhr', {exact: true}).isVisible(), true);
  assert.equal(await card(54).getByText(/muss der Kunde persönlich in der Galerie erscheinen/).isVisible(), true);
  assert.equal(await history.getByRole('button', {name: /Rückgabe.*melden|Überweisung.*markieren/}).count(), 0);

  const priceRows = order => order.locator('.rental-price-row').evaluateAll(rows => rows.map(row =>
    Array.from(row.querySelectorAll('dt, dd span'), cell => cell.textContent.trim())));
  assert.deepEqual(await priceRows(card(53)), [
    ['Mietgebühr pro Tag:', '25,00', '€'], ['Mietgebühr für 1 Tag:', '25,00', '€'],
    ['Kaution:', '175,00', '€'], ['Leihe gesamt:', '200,00', '€']
  ]);
  assert.deepEqual(await priceRows(card(54)), [
    ['Mietgebühr pro Tag:', '25,00', '€'], ['Mietgebühr für 2 Tage:', '50,00', '€'],
    ['Kaution:', '175,00', '€'], ['Leihe gesamt:', '225,00', '€']
  ]);
  assert.deepEqual(await priceRows(recentCard(45)), [
    ['Mietgebühr pro Tag:', '25,00', '€'], ['Mietgebühr für 1 Tag:', '25,00', '€'], ['Leihe gesamt:', '25,00', '€']
  ]);
  assert.match(await recentCard(45).locator('.rental-deposit-note').innerText(), /175,00.*bereits bezahlt/);
  assert.deepEqual(await priceRows(recentCard(46)), [
    ['Mietgebühr pro Tag:', '25,00', '€'], ['Mietgebühr für 2 Tage:', '50,00', '€'], ['Leihe gesamt:', '50,00', '€']
  ]);
  assert.equal((await priceRows(recentCard(47))).length, 0);
  assert.match(await recentCard(47).innerText(), /Gekauftes Testwerk · Kauf/);

  for (const width of [1380, 800, 320]) {
    await history.setViewportSize({width, height: 900});
    const titleStyle = await card(54).locator('.rental-title').evaluate(title => {
      const style = getComputedStyle(title);
      const parentStyle = getComputedStyle(title.parentElement);
      return {weight: style.fontWeight, size: style.fontSize, family: style.fontFamily,
        parentSize: parentStyle.fontSize, parentFamily: parentStyle.fontFamily};
    });
    assert.equal(titleStyle.weight, '700');
    assert.equal(titleStyle.size, titleStyle.parentSize);
    assert.equal(titleStyle.family, titleStyle.parentFamily);
    const layout = await card(54).evaluate(item => {
      const bounds = selector => item.querySelector(selector).getBoundingClientRect();
      const priceRows = [...item.querySelectorAll('.rental-price-row')];
      const rows = priceRows.map(row => {
        const [number, currency] = row.querySelectorAll('dd span');
        const comma = number.textContent.indexOf(',');
        const range = document.createRange();
        range.setStart(number.firstChild, comma);
        range.setEnd(number.firstChild, comma + 1);
        const label = row.querySelector('dt');
        const labelText = document.createRange();
        labelText.selectNodeContents(label);
        const currencyText = document.createRange();
        currencyText.selectNodeContents(currency);
        return {label: label.getBoundingClientRect().left, labelLines: labelText.getClientRects().length,
          currency: currency.getBoundingClientRect().left, comma: range.getBoundingClientRect().left,
          amountRight: number.getBoundingClientRect().right, currencyRight: currencyText.getBoundingClientRect().right,
          amountWeight: getComputedStyle(number).fontWeight, currencyWeight: getComputedStyle(currency).fontWeight};
      });
      const totalRule = getComputedStyle(item.querySelector('.rental-total'), '::before');
      return {rows, priceRight: bounds('.rental-prices').right, itemRight: item.getBoundingClientRect().right,
        headingInset: bounds('h2').top - item.getBoundingClientRect().top,
        summaryGap: bounds('.order-summary').top - bounds('h2').bottom,
        titleGap: bounds('.rental-title').top - bounds('.order-summary').bottom,
        pricesGap: bounds('.rental-prices').top - bounds('.rental-title').bottom,
        dailyPriceGap: priceRows[1].getBoundingClientRect().top - priceRows[0].getBoundingClientRect().bottom,
        priceBottom: bounds('.rental-prices').bottom, appointmentsTop: bounds('.rental-appointments').top,
        appointmentsGap: bounds('.rental-appointments p:nth-child(2)').top - bounds('.rental-appointments p:first-child').bottom,
        presenceGap: bounds('.rental-presence-note').top - bounds('.rental-appointments p:nth-child(2)').bottom,
        appointmentsBottom: bounds('.rental-appointments').bottom, buttonTop: bounds('.continue-rental').top,
        totalRuleRight: bounds('.rental-total').right - parseFloat(totalRule.right), totalRuleWidth: totalRule.borderTopWidth};
    });
    for (const row of layout.rows) {
      for (const column of ['label', 'currency', 'comma']) {
        assert.ok(Math.abs(row[column] - layout.rows[0][column]) < 0.6, `Spalte ${column} bei ${width} px: ${JSON.stringify(layout.rows)}`);
      }
      assert.ok(row.amountRight < row.currency);
      assert.equal(row.currencyWeight, '400');
      if (width >= 800) assert.equal(row.labelLines, 1);
    }
    assert.equal(layout.rows.at(-1).amountWeight, '700');
    assert.ok(layout.priceRight <= layout.itemRight);
    assert.ok(layout.headingInset >= 8 && layout.headingInset <= 12);
    assert.ok(layout.summaryGap >= 15 && layout.summaryGap <= 17);
    assert.ok(layout.titleGap >= 23 && layout.titleGap <= 27);
    assert.ok(layout.pricesGap >= 4 && layout.pricesGap <= 6);
    assert.ok(layout.dailyPriceGap >= 21 && layout.dailyPriceGap <= 24);
    const appointmentsGap = layout.appointmentsTop - layout.priceBottom;
    assert.ok(appointmentsGap >= 25 && appointmentsGap <= 30);
    assert.ok(layout.appointmentsGap <= 5);
    assert.ok(layout.presenceGap >= 12);
    assert.ok(layout.buttonTop - layout.appointmentsBottom >= 18);
    assert.equal(layout.totalRuleWidth, '1px');
    const ruleOverhang = layout.totalRuleRight - layout.rows.at(-1).currencyRight;
    assert.ok(ruleOverhang >= 0 && ruleOverhang <= 8);
  }
  await history.goto(new URL('/#/terms', app).href);
  await history.getByRole('heading', {name: 'Lieferung und Abholung bei Leihen'}).waitFor();
  assert.equal(await history.getByText(/Die Lieferung ist frühestens am Tag nach der Buchung möglich/).isVisible(), true);
  assert.equal(await history.getByText(/Zum jeweiligen Termin muss jemand am Lieferort anwesend sein/).isVisible(), true);

  const employee = await visit('EMPLOYEE', 'staff-orders');
  await employee.getByText('Rückgabe am Montag, 14.12.2026 von 08:00 bis 17:00 Uhr', {exact: true}).waitFor();
  assert.equal(await orderHeadings(employee).count(), 4);
  const inspection = employee.getByRole('region', {name: 'Rental Return', exact: true});
  await inspection.getByRole('button', {name: 'Simulate QR Scan'}).click();
  const confirmReturn = inspection.getByRole('button', {name: 'Confirm Rental Return'});
  await confirmReturn.waitFor();
  assert.equal(await confirmReturn.isDisabled(), true);
  for (const check of await inspection.getByRole('checkbox').all()) await check.check();
  assert.equal(await confirmReturn.isDisabled(), true);
  await inspection.getByRole('radio', {name: 'Major Damage'}).check();
  await inspection.getByLabel('Bemerkungen (optional)').fill('Rahmen beschädigt');
  await confirmReturn.click();
  await employee.getByText('Bestellung #42 wurde aus den offenen Bestellungen entfernt.').waitFor();
  assert.equal(await orderCard(employee, 42).count(), 0);
  assert.equal(await employee.getByRole('button', {name: /Überweisung.*markieren/}).count(), 0);
  const admin = await visit('ADMIN', 'staff-orders');
  await orderCard(admin, 42).getByText('Rückgabe nach Prüfung gemeldet.', {exact: true}).waitFor();
  assert.equal(await orderCard(admin, 40).getByRole('button', {name: 'Confirm Sale Pickup', exact: true}).count(), 0);
  assert.match(await orderCard(admin, 42).locator('.order-summary').innerText(), /Abgeschlossen/);
  await admin.getByText('Rahmen beschädigt', {exact: false}).waitFor();
  assert.equal(await admin.getByRole('button', {name: /Überweisung.*markieren/}).count(), 0);
  await admin.getByRole('button', {name: 'Schadensfall als geprüft markieren'}).click();
  await admin.getByText(/Führe die Überweisung im Onlinebanking aus/).waitFor();
  await admin.getByRole('button', {name: 'Überweisung als veranlasst markieren', exact: true}).click();
  await admin.getByText('Kautionsüberweisung veranlasst.', {exact: true}).waitFor();

  const checkout = await visit('CUSTOMER', 'checkout');
  const notice = checkout.getByText('Die Überweisung der Kaution wurde veranlasst und wird innerhalb der nächsten drei Tage auf deinem Bankkonto wirksam.');
  await notice.waitFor();
  assert.match(await checkout.locator('vag-deposit-notices').innerText(), /Testwerk für Rückgabe.*125,00/);
  await checkout.clock.fastForward(31_000);
  await notice.waitFor({state: 'detached'});
  assert.deepEqual(actions, ['/api/staff/orders/42/items/7/pickup', '/api/admin/orders/42/items/7/damage-review', '/api/admin/orders/42/items/7/deposit-transfer']);
  console.log('Edge: neueste Kundenbestellungen, Mietpreise, Abholung und Rückgabe, Kautionsmeldung und Hinweisablauf geprüft.');
} finally {
  await browser.close();
}
