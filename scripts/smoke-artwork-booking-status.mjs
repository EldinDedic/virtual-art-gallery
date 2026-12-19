import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert.ok(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const artworks = [
  {artworkId: 1, title: 'Vermietetes Testwerk'},
  {artworkId: 2, title: 'Verkauftes Testwerk'},
  {artworkId: 3, title: 'Zeitgleich vermietetes Testwerk'},
  {artworkId: 4, title: 'Verfügbares Testwerk'}
].map(artwork => ({...artwork, price: 125, rentPrice: 15, availabilityStatus: 'BOTH'}));
const bookings = {1: 'RENTED', 2: 'SOLD'};
const customer = {username: 'fixture-customer', roles: [{authority: 'ROLE_CUSTOMER'}]};
const browser = await chromium.launch({channel: 'msedge', headless: true});

try {
  async function visit(path, stored = []) {
    const page = await browser.newPage({locale: 'de-AT', viewport: {width: 1380, height: 900}});
    await page.clock.install({time: new Date('2026-12-10T12:00:00Z')});
    await page.addInitScript(selection => {
      sessionStorage.setItem('vag-token', 'fixture-session');
      if (selection.length) localStorage.setItem('vag-guest-cart', JSON.stringify(selection));
    }, stored);
    await page.route('**/api/**', async route => {
      const {pathname} = new URL(route.request().url());
      if (pathname === '/api/me') {
        await route.fulfill({json: customer});
      } else if (pathname === '/api/public/artworks') {
        await route.fulfill({json: artworks.map(artwork => ({
          ...artwork, bookingStatus: bookings[artwork.artworkId] ?? 'AVAILABLE'
        }))});
      } else if (pathname === '/api/public/artwork-bookings') {
        await route.fulfill({json: bookings});
      } else {
        await route.fulfill({json: []});
      }
    });
    await page.goto(new URL('/#/' + path, app).href);
    return page;
  }

  const gallery = await visit('artworks');
  const card = index => gallery.locator('article.artwork-card')
    .filter({has: gallery.getByRole('heading', {name: artworks[index].title, exact: true})});
  const bookingButtons = artwork => artwork.getByRole('button', {name: /^(Mieten|Kaufen)$/});
  for (const [index, label] of [[0, 'Kunstwerk wurde vermietet'], [1, 'Kunstwerk wurde verkauft']]) {
    await card(index).getByText(label, {exact: true}).waitFor();
    assert.equal(await bookingButtons(card(index)).count(), 0);
  }
  const staleButton = card(2).getByRole('button', {name: 'Mieten', exact: true});
  await staleButton.waitFor();
  bookings[3] = 'RENTED';
  await staleButton.click();
  await card(2).getByText('Kunstwerk wurde vermietet', {exact: true}).waitFor();
  assert.equal(await bookingButtons(card(2)).count(), 0);
  assert.equal(await gallery.getByRole('link', {name: /Warenkorb \(\d/}).count(), 0);
  delete bookings[1];
  await gallery.clock.fastForward(16_000);
  await card(0).getByRole('button', {name: 'Mieten', exact: true}).waitFor();
  assert.equal(await bookingButtons(card(0)).count(), 2);
  assert.equal(await bookingButtons(card(1)).count(), 0);

  const checkout = await visit('checkout', [
    {artworkId: 2, type: 'BUYING'}, {artworkId: 3, type: 'RENTING'}, {artworkId: 4, type: 'BUYING'}
  ]);
  const summary = checkout.getByRole('region', {name: 'Bestellübersicht'});
  await summary.getByText(artworks[3].title, {exact: true}).waitFor();
  assert.equal(await summary.getByRole('listitem').count(), 1);
  await checkout.getByText('Mindestens ein ausgewähltes Werk ist nicht mehr wie gewünscht verfügbar.', {exact: true}).waitFor();
  console.log('Edge: vermietet, verkauft, Prüfung beim Auswählen, Wiederfreigabe und Gastwarenkorb geprüft.');
} finally {
  await browser.close();
}
