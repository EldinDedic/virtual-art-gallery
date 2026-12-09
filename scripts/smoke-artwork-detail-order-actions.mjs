import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:18086');
assert.equal(app.protocol, 'http:');
assert(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const rental = {
  artworkId: 7, title: 'Testwerk für die Leihe', description: 'Eine Beschreibung des Testwerks.',
  price: 240, rentPrice: 25, availabilityStatus: 'BOTH',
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
  const rentalChecks = [];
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
        await route.fulfill({json: [rental, purchase]});
        break;
      case `/api/public/artworks/${rental.artworkId}/details`:
        await route.fulfill({json: {}});
        break;
      case '/api/public/login':
      case '/api/me':
        await route.fulfill({json: customer});
        break;
      case `/api/orders/rental-availability/${rental.artworkId}`:
        rentalChecks.push(Object.fromEntries(url.searchParams));
        await route.fulfill({status: 204});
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
    assert.equal(await dialog.getByRole('img', {name: rental.title, exact: true}).isVisible(), true);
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
    assert.match(text, /240,00/);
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
  assert.deepEqual(rentalChecks, []);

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
  assert.equal(await rent.getAttribute('aria-pressed'), 'true');
  assert.equal(await rent.evaluate(el => getComputedStyle(el).backgroundColor), selectionHoverColor);
  await page.mouse.move(0, 120);
  assert.equal(await rent.evaluate(el => getComputedStyle(el).backgroundColor), selectionColor);
  assert.match(await rent.evaluate(el => getComputedStyle(el).boxShadow), /inset/);
  await buy.click();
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
  const from = checkout.getByLabel('Leihe von', {exact: true});
  const through = checkout.getByLabel('Leihe bis', {exact: true});
  const today = await from.getAttribute('min');
  assert.match(today, /^\d{4}-\d{2}-\d{2}$/);
  await from.fill(today);
  await through.fill(today);
  await checkout.getByRole('button', {name: 'Zeitraum übernehmen', exact: true}).click();
  await checkout.getByText(`Leihe vom ${today} bis ${today}`, {exact: true}).waitFor();
  assert.deepEqual(rentalChecks, [{from: today, through: today}]);
  const pay = checkout.getByRole('button', {name: 'Testzahlung ausführen', exact: true});
  assert.equal(await pay.isEnabled(), true);
  assert.equal(await pay.evaluate(el => getComputedStyle(el).backgroundColor), 'rgb(29, 85, 76)');
  await pay.hover();
  assert.equal(await pay.evaluate(el => getComputedStyle(el).backgroundColor), 'rgb(29, 85, 76)');
  assert.deepEqual(pageErrors, []);
  console.log('Edge: Werkdetails, Galerie-Vorschaubilder im Warenkorb, Mobilbreite und Mietablauf geprüft.');
} finally {
  await browser.close();
}
