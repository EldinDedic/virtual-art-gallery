import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const rental = {
  artworkId: 7, title: 'Testwerk für die Leihe', description: 'Eine Beschreibung des Testwerks.',
  price: 175, rentPrice: 25, availabilityStatus: 'BOTH',
  galleryThumbnailUrl: '/vag-assets/fixture-cart-rental.svg',
  imageDtoList: {thumbnailUrl: '/vag-assets/fixture-cart-rental-auto.svg'}
};
const purchase = {
  artworkId: 8, title: 'Testwerk für den Kauf', price: 120, availabilityStatus: 'BUYING',
  imageDtoList: {thumbnailUrl: '/vag-assets/fixture-cart-purchase.svg'}
};
const customer = {username: 'fixture-customer', roles: [{authority: 'ROLE_CUSTOMER'}], token: 'fixture-session'};
const browser = await chromium.launch({channel: 'msedge', headless: true});
try {
  const page = await browser.newPage({locale: 'de-AT', viewport: {width: 1380, height: 900}});
  await page.clock.setFixedTime(new Date('2026-12-09T12:00:00Z'));
  const rentalQuotes = [];
  let continuation = false;
  let raceInCart = false;
  let calendarToday = '2026-12-09';
  const pageErrors = [];
  page.on('pageerror', error => pageErrors.push(error));
  await page.route('**/vag-assets/fixture-cart-*.svg', route => route.fulfill({
    contentType: 'image/svg+xml',
    body: '<svg xmlns="http://www.w3.org/2000/svg" width="90" height="120"><rect width="90" height="120" fill="#75669F"/></svg>'
  }));
  await page.route('**/api/**', async route => {
    const url = new URL(route.request().url());
    switch (url.pathname) {
      case '/api/public/artworks':
        await route.fulfill({json: [{...rental, bookingStatus: continuation ? 'RENTED' : 'AVAILABLE'}, purchase]});
        break;
      case '/api/public/artwork-bookings':
        await route.fulfill({json: continuation ? {[rental.artworkId]: 'RENTED'} : {}});
        break;
      case '/api/orders':
        await route.fulfill({json: [{
          id: 42, customerId: 1, date: '2026-12-09', status: 'PAID', paymentStatus: 'SIMULATED', total: 250,
          items: [{artworkId: rental.artworkId, title: rental.title, type: 'RENTING', amount: 250, continuationAvailable: true}]
        }]});
        break;
      case `/api/public/artworks/${rental.artworkId}/details`:
        await route.fulfill({json: {}});
        break;
      case '/api/public/login':
      case '/api/me':
        await route.fulfill({json: customer});
        break;
      case `/api/orders/rental-calendar/${rental.artworkId}`:
        await route.fulfill({json: {
          today: calendarToday, maxDays: 30, rentable: !raceInCart, continuationOnly: continuation,
          blockedPeriods: [{from: '2026-12-17', through: '2026-12-21'}],
          continuationStarts: continuation ? ['2026-12-14'] : [],
          holidays: ['2026-12-25', '2026-12-26', '2027-01-01', '2027-01-06']
        }});
        break;
      case `/api/orders/rental-quote/${rental.artworkId}`:
        rentalQuotes.push(Object.fromEntries(url.searchParams));
        await route.fulfill({json: continuation
          ? {rentalAmount:25, depositDue:0, paidDeposit:175, total:25, continuation:true,
             deliveryOn:null, pickupOn:'2026-12-15'}
          : {rentalAmount:75, depositDue:175, paidDeposit:null, total:250, continuation:false,
             deliveryOn:'2026-12-10', pickupOn:'2026-12-14'}
        });
        break;
      default:
        await route.fulfill({json: []});
    }
  });

  const card = name => page.locator('main article.artwork-card')
    .filter({has: page.getByRole('heading', {name, exact: true})});
  const nav = page.getByRole('navigation', {name: 'Hauptnavigation'});
  const dialog = page.getByRole('dialog', {name: 'Werkdetails', exact: true});
  const facts = dialog.getByRole('region', {name: 'Werkangaben', exact: true});

  async function checkArtworkDetail() {
    await card(rental.title).getByRole('button', {name: 'Details ansehen', exact: true}).click();
    await facts.getByRole('heading', {name: rental.title, exact: true}).waitFor();
    await dialog.getByRole('img', {name: rental.title, exact: true}).waitFor();
    assert.equal(await facts.getByText(rental.description, {exact: true}).isVisible(), true);
    assert.equal(await facts.getByText('Kaufpreis inkl. UST', {exact: true}).isVisible(), true);
    assert.equal(await facts.getByText('Täglicher Mietsatz inkl. UST', {exact: true}).isVisible(), true);
    for (const label of ['Zum Kauf in den Warenkorb', 'Leihe in den Warenkorb']) {
      assert.equal(await dialog.getByRole('button', {name: label, exact: true, includeHidden: true}).count(), 0);
    }
    assert.equal(await dialog.locator('input[type="date"]').count(), 0);
    assert.equal(await facts.getByRole('button', {includeHidden: true}).count(), 0);
    await facts.getByText('Werkdetails werden geladen …', {exact: true}).waitFor({state: 'detached'});
    const text = await facts.innerText();
    assert.match(text, /175,00/);
    assert.match(text, /25,00/);
    await dialog.getByRole('button', {name: 'Schließen', exact: true}).click();
    return text;
  }

  await page.goto(new URL('/#/artworks', app).href);
  const guestDetail = await checkArtworkDetail();
  await nav.getByRole('link', {name: 'Anmelden', exact: true}).click();
  const login = page.locator('main form');
  await login.getByLabel('Benutzername', {exact: true}).fill(customer.username);
  await login.getByLabel('Passwort', {exact: true}).fill('fixture-password');
  await login.getByRole('button', {name: 'Anmelden', exact: true}).click();
  await page.waitForURL('**/#/artworks');
  assert.equal(await checkArtworkDetail(), guestDetail);
  assert.deepEqual(rentalQuotes, []);

  const rent = card(rental.title).getByRole('button', {name: 'Mieten', exact: true});
  const buy = card(purchase.title).getByRole('button', {name: 'Kaufen', exact: true});
  const galleryPreviews = await Promise.all([rental, purchase].map(artwork =>
    card(artwork.title).locator('.image-button img').getAttribute('src')));
  assert.deepEqual(galleryPreviews, [rental.galleryThumbnailUrl, purchase.imageDtoList.thumbnailUrl]);
  const selectionColor = 'rgb(176, 202, 11)';
  const selectionHoverColor = 'rgb(0, 128, 0)';
  await rent.hover();
  assert.equal(await rent.evaluate(el => getComputedStyle(el).backgroundColor), 'rgb(40, 91, 154)');
  await rent.click();
  await rent.and(page.locator('[aria-pressed="true"]')).waitFor();
  assert.equal(await rent.getAttribute('aria-pressed'), 'true');
  assert.equal(await rent.evaluate(el => getComputedStyle(el).backgroundColor), selectionHoverColor);
  await page.mouse.move(0, 120);
  assert.equal(await rent.evaluate(el => getComputedStyle(el).backgroundColor), selectionColor);
  assert.match(await rent.evaluate(el => getComputedStyle(el).boxShadow), /inset/);
  await buy.click();
  await buy.and(page.locator('[aria-pressed="true"]')).waitFor();
  assert.equal(await buy.getAttribute('aria-pressed'), 'true');
  assert.equal(await buy.evaluate(el => getComputedStyle(el).backgroundColor), selectionHoverColor);
  await page.mouse.move(0, 120);
  assert.equal(await buy.evaluate(el => getComputedStyle(el).backgroundColor), selectionColor);
  const acquire = page.getByRole('button', {name: 'Zum Warenkorb (2)', exact: true});
  assert.equal(await acquire.evaluate(el => getComputedStyle(el).backgroundColor), selectionColor);
  await acquire.hover();
  assert.equal(await acquire.evaluate(el => getComputedStyle(el).backgroundColor), selectionColor);
  await nav.getByRole('link', {name: 'Warenkorb (2)', exact: true}).click();
  await page.waitForURL('**/#/checkout');
  const checkout = page.locator('vag-checkout');
  await checkout.getByText(purchase.title, {exact: true}).waitFor();
  await checkout.getByText('Kauf', {exact: true}).waitFor();
  const previews = checkout.locator('.checkout-artwork-image');
  assert.deepEqual(await previews.evaluateAll(images => images.map(image => image.getAttribute('src'))), galleryPreviews);
  for (const image of await previews.all()) {
    await image.scrollIntoViewIfNeeded();
    assert.equal(await image.evaluate(async image => {
      await image.decode();
      const bounds = image.getBoundingClientRect();
      const title = image.parentElement.querySelector('strong').getBoundingClientRect();
      return bounds.right < title.left && getComputedStyle(image).objectFit === 'contain';
    }), true);
  }
  await page.setViewportSize({width: 320, height: 900});
  assert.equal(await checkout.locator('.checkout-summary').evaluate(summary =>
    summary.scrollWidth <= summary.clientWidth), true);
  const date = day => checkout.locator(`[data-date="2026-12-${String(day).padStart(2, '0')}"]`);
  raceInCart = true;
  await checkout.getByRole('button', {name: 'Leihe von', exact: true}).click();
  await checkout.getByText('Das Werk ist derzeit nicht zur Leihe verfügbar.', {exact: true}).waitFor();
  assert.equal(await checkout.getByText(rental.title, {exact: true}).isVisible(), true);
  await checkout.getByRole('button', {name: 'Leihe von', exact: true}).click();
  raceInCart = false;
  await checkout.getByRole('button', {name: 'Leihe von', exact: true}).click();
  await date(11).waitFor();
  for (const day of [9, 10]) {
    assert.equal(await date(day).isDisabled(), true);
    assert.equal(await date(day).evaluate(el => getComputedStyle(el).backgroundColor), 'rgb(233, 233, 235)');
  }
  for (const day of [12, 13, 14, 21, 28]) assert.equal(await date(day).isDisabled(), true);
  assert.equal(await date(11).isEnabled(), true);
  assert.equal(await date(22).isEnabled(), true);
  await date(23).click();
  await checkout.getByRole('button', {name: 'Leihe bis', exact: true}).click();
  assert.equal(await date(23).isEnabled(), true);
  assert.equal(await date(24).isDisabled(), true);
  assert.equal(await date(25).isDisabled(), true);
  assert.equal(await date(27).isEnabled(), true);
  await checkout.getByRole('button', {name: 'Leihe von', exact: true}).click();
  const januaryRequest = page.waitForRequest(request => new URL(request.url()).searchParams.get('monthStart') === '2027-01-01');
  await checkout.getByRole('button', {name: 'Nächster Monat', exact: true}).click();
  await januaryRequest;
  const january7 = checkout.locator('[data-date="2027-01-07"]');
  await january7.waitFor();
  assert.equal(await january7.isDisabled(), true);
  await checkout.getByRole('button', {name: 'Vorheriger Monat', exact: true}).click();
  await date(11).waitFor();
  assert.equal(await date(11).isEnabled(), true);
  await date(11).click();
  await checkout.getByRole('button', {name: 'Leihe bis', exact: true}).click();
  for (const day of [11, 12, 17, 22]) assert.equal(await date(day).isDisabled(), true);
  assert.equal(await date(13).isEnabled(), true);
  assert.equal(await checkout.locator('vag-rental-period').evaluate(calendar =>
    calendar.scrollWidth <= calendar.clientWidth), true);
  await date(13).click();
  await checkout.getByRole('button', {name: 'Zeitraum übernehmen', exact: true}).click();
  await checkout.getByText('Leihe von Fr, 11. Dez. 2026 bis So, 13. Dez. 2026', {exact: true}).waitFor();
  assert.equal(await checkout.getByText('Abholung am Do, 10. Dez. 2026 zwischen 08:00 – 17:00 Uhr', {exact: true}).isVisible(), true);
  const rentalReturn = checkout.getByText('Rückgabe am Mo, 14. Dez. 2026 zwischen 08:00 – 17:00 Uhr', {exact: true});
  assert.equal(await rentalReturn.isVisible(), true);
  assert.match(await checkout.locator('.checkout-total').innerText(), /370,00/);
  assert.equal(await checkout.getByText(/^Kaution · .*175,00/).isVisible(), true);
  assert.equal(await checkout.getByText(/Kaution bereits bezahlt/).count(), 0);
  const summary = checkout.getByRole('region', {name: 'Bestellübersicht'});
  const rentalLine = summary.getByRole('listitem').filter({hasText: rental.title});
  const purchaseLine = summary.getByRole('listitem').filter({hasText: purchase.title});
  const rentalEdit = rentalLine.getByRole('button', {name: 'Zeitraum ändern', exact: true});
  assert.deepEqual(await rentalLine.locator('time').evaluateAll(elements => elements.map(date => date.dateTime)),
    ['2026-12-11', '2026-12-13', '2026-12-10', '2026-12-14']);
  const depositRefund = 'Ist das Bild bei der Rückgabe nach der letzten Leihperiode in einwandfreiem Zustand, '
    + 'wird die Kaution per Sofortüberweisung zurückgezahlt.';
  assert.equal(await rentalLine.getByText(/250,00/).count(), 0);
  assert.equal(await purchaseLine.getByText(/120,00/).isVisible(), true);
  assert.equal(await purchaseLine.getByText(/Mietgebühr pro Tag/).count(), 0);
  for (const width of [1380, 800, 320]) {
    await page.setViewportSize({width, height: 900});
    const [edit, remove, returnDate, fee, dailyRate, note, deposit] = await Promise.all([
      rentalEdit,
      rentalLine.getByRole('button', {name: 'Entfernen', exact: true}),
      rentalReturn,
      rentalLine.getByText(/^Mietgebühr · .*75,00/),
      rentalLine.getByText(/^Mietgebühr pro Tag · .*25,00/),
      rentalLine.getByText('Der Kaufpreis des Bildes dient als Kaution. ' + depositRefund, {exact: true}),
      rentalLine.getByText(/^Kaution · .*175,00/)
    ].map(locator => locator.boundingBox()));
    assert.ok(edit && remove && returnDate && fee && dailyRate && note && deposit);
    assert.ok(dailyRate.y >= returnDate.y + returnDate.height && fee.y >= returnDate.y + returnDate.height);
    assert.ok(edit.y >= Math.max(fee.y + fee.height, dailyRate.y + dailyRate.height));
    assert.ok(note.y >= Math.max(edit.y + edit.height, remove.y + remove.height) && deposit.y >= note.y + note.height);
    assert.ok(Math.abs((fee.x + fee.width) - (deposit.x + deposit.width)) <= 1);
    assert.equal(await summary.evaluate(element => element.scrollWidth <= element.clientWidth), true);
    if (width === 1380) {
      assert.ok(edit.x + edit.width <= remove.x && Math.abs(edit.y - remove.y) <= 1);
      assert.ok(dailyRate.x + dailyRate.width < fee.x && Math.abs((fee.y + fee.height) - (dailyRate.y + dailyRate.height)) <= 2);
      assert.ok(Math.abs(edit.x - note.x) <= 1);
      assert.equal(await rentalLine.locator('.checkout-line-details > p').evaluateAll(paragraphs =>
        paragraphs.every(paragraph => [...paragraph.querySelectorAll('time, .checkout-appointment-hours')]
          .every(part => Math.abs(part.getBoundingClientRect().top - paragraph.getBoundingClientRect().top) <= 2))), true);
    } else if (width === 320) {
      assert.ok(fee.y >= dailyRate.y + dailyRate.height);
      assert.ok(note.x < edit.x);
    }
  }
  assert.deepEqual(rentalQuotes, [{from: '2026-12-11', through: '2026-12-13'}]);
  const pay = checkout.getByRole('button', {name: 'Testzahlung ausführen', exact: true});
  assert.equal(await pay.isEnabled(), true);
  assert.equal(await pay.evaluate(el => getComputedStyle(el).backgroundColor), 'rgb(29, 85, 76)');
  await pay.hover();
  assert.equal(await pay.evaluate(el => getComputedStyle(el).backgroundColor), 'rgb(29, 85, 76)');

  continuation = true;
  calendarToday = '2026-12-13';
  await rentalEdit.click();
  assert.equal(await pay.isDisabled(), true);
  await page.goto(new URL('/#/orders', app).href);
  await page.getByRole('button', {name:'Anschlussleihe buchen', exact:true}).click();
  await page.waitForURL('**/#/checkout');
  const continuationCalendar = page.waitForRequest(request => {
    const url = new URL(request.url());
    return url.pathname === `/api/orders/rental-calendar/${rental.artworkId}`
      && url.searchParams.get('continuationOnly') === 'true';
  });
  await checkout.getByRole('button', {name:'Leihe von', exact:true}).click();
  await continuationCalendar;
  await date(14).waitFor();
  assert.equal(await date(16).isDisabled(), true);
  await date(14).click();
  await checkout.getByRole('button', {name:'Leihe bis', exact:true}).click();
  await date(14).click();
  await checkout.getByRole('button', {name:'Zeitraum übernehmen', exact:true}).click();
  await checkout.getByText(/^Kaution bereits bezahlt · .*175,00/).waitFor();
  assert.equal(await rentalLine.getByText(/^Mietgebühr pro Tag · .*25,00/).isVisible(), true);
  assert.equal(await rentalLine.getByText(depositRefund, {exact: true}).isVisible(), true);
  assert.equal(await checkout.getByText(/^Kaution ·/).count(), 0);
  assert.equal(await checkout.getByText('Das Bild bleibt bei dir.', {exact: true}).isVisible(), true);
  assert.equal(await rentalLine.getByText('Rückgabe am Di, 15. Dez. 2026 zwischen 08:00 – 17:00 Uhr', {exact: true}).isVisible(), true);
  assert.equal(await rentalLine.getByText(/^Abholung am/).count(), 0);
  assert.match(await checkout.locator('.checkout-total').innerText(), /145,00/);
  assert.deepEqual(rentalQuotes.at(-1), {from:'2026-12-14', through:'2026-12-14', continuationOnly:'true'});
  await purchaseLine.getByRole('button', {name: 'Entfernen', exact: true}).click();
  await purchaseLine.waitFor({state: 'detached'});
  assert.match(await checkout.locator('.checkout-total').innerText(), /25,00/);
  assert.deepEqual(pageErrors, []);
  console.log('Edge: Werkdetails, Kauf und Leihe im Warenkorb bei 1380, 800 und 320 px, Kaution und Anschlussleihe geprüft.');
} finally {
  await browser.close();
}
