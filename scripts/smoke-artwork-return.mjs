import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert.ok(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const artists = [{artistId: 501, fullName: 'Testkünstler'}, {artistId: 902, fullName: 'Weiterer Künstler'}];
const works = Array.from({length: 26}, (_, index) => ({
  artworkId: 1000 + index * 3,
  artistId: index < 20 ? artists[0].artistId : artists[1].artistId,
  title: `Werk ${String(index === 13 ? 13 : index + 1).padStart(2, '0')}`,
  description: 'Synthetisches Testwerk', size: '60 x 80 cm', availabilityStatus: 'BOTH',
  price: 250, rentPrice: 25, responseTechniqueDto: {name: 'Öl'},
  imageDtoList: {imageUrl: '/vag-assets/fixture-artwork-return.svg'}
}));
const target = works[12];
const nextWork = works[14];
target.galleryThumbnailUrl = '/vag-assets/fixture-gallery-preview.svg';
const additional = ['/vag-assets/fixture-detail-1.svg', '/vag-assets/fixture-detail-2.svg'];
const browser = await chromium.launch({channel: 'msedge', headless: true});

try {
  for (const [role, width, artistGallery] of [
    ['visitor', 1380, false], ['customer', 390, true], ['admin', 1000, false], ['employee', 900, true]
  ]) {
    const page = await browser.newPage({locale: 'de-AT', viewport: {width, height: 900}});
    const staff = role === 'admin' || role === 'employee';
    const pageErrors = [];
    const catalogReads = [];
    let statisticsReads = 0;
    const favorites = new Map(works.slice(0, 20).map(work => [work.artworkId, {
      artworkId: work.artworkId, stars: null, favorite: true
    }]));
    page.on('pageerror', error => pageErrors.push(error));
    if (role !== 'visitor') {
      await page.addInitScript(token => sessionStorage.setItem('vag-token', token), `fixture-${role}-session`);
    }
    await page.route('**/vag-assets/fixture-*.svg', route => route.fulfill({
      contentType: 'image/svg+xml',
      body: '<svg xmlns="http://www.w3.org/2000/svg" width="140" height="180"><rect width="140" height="180" fill="#75669F"/></svg>'
    }));
    await page.route('**/api/**', async route => {
      const {pathname, searchParams} = new URL(route.request().url());
      if (pathname === '/api/me') {
        return route.fulfill({json: {username: `fixture-${role}`, roles: [{authority: `ROLE_${role.toUpperCase()}`}]}});
      }
      if (pathname === '/api/public/artists') return route.fulfill({json: artists});
      if (pathname === '/api/customer/wall') return route.fulfill({status: 204});
      if (pathname === `/api/public/artworks/${target.artworkId}/additional-images`) {
        return route.fulfill({json: additional.map(imageUrl => ({imageUrl}))});
      }
      if (pathname === '/api/public/artworks') {
        const artistId = searchParams.get('artistId');
        catalogReads.push(artistId);
        return route.fulfill({json: artistId === null ? works : works.filter(work => work.artistId === Number(artistId))});
      }
      if (pathname === '/api/public/artwork-bookings' || pathname.endsWith('/details')) return route.fulfill({json: {}});
      if (pathname === '/api/staff/artwork-statistics') {
        statisticsReads++;
        return route.fulfill({json: works.map(({artworkId}) => ({artworkId, average: 4.5, ratingCount: 2, favorites: 1, viewers: 2}))});
      }
      if (pathname === '/api/customer/artwork-interactions') return route.fulfill({json: [...favorites.values()]});
      const favorite = pathname.match(/^\/api\/customer\/artwork-interactions\/(\d+)\/favorite$/);
      if (favorite) {
        const artworkId = Number(favorite[1]);
        const previous = favorites.get(artworkId) ?? {artworkId, stars: null, favorite: false};
        favorites.set(artworkId, {...previous, favorite: route.request().postDataJSON().favorite});
        return route.fulfill({status: 204});
      }
      if (pathname.endsWith('/view')) return route.fulfill({status: 204});
      return route.fulfill({json: []});
    });

    const card = work => page.locator(`.artwork-card[data-artwork-id="${work.artworkId}"]`);
    const cards = page.locator('.artwork-card');
    const dialog = page.getByRole('dialog', {name: 'Werkdetails', exact: true});
    const back = dialog.getByRole('button', {name: 'Zurück zur Kunstwerkübersicht', exact: true});
    const statistics = scope => scope.getByRole('region', {name: 'Kunstwerkstatistik'});
    const search = page.getByLabel('Suchen', {exact: true});
    const filterSelect = label => page.locator('.gallery-filters label').filter({hasText: new RegExp('^' + label)}).locator('select');
    const availability = filterSelect('Verfügbarkeit');
    const technique = filterSelect('Technik');
    const sort = filterSelect('Sortieren');
    const price = page.getByLabel('Preis bis (EUR)', {exact: true});

    async function setFilters() {
      await search.fill('Werk');
      await availability.selectOption('RENTING');
      await technique.selectOption('Öl');
      await sort.selectOption('title');
      await price.fill('500');
    }

    async function expectFilters() {
      assert.equal(await search.inputValue(), 'Werk');
      assert.equal(await availability.inputValue(), 'RENTING');
      assert.equal(await technique.inputValue(), 'Öl');
      assert.equal(await sort.inputValue(), 'title');
      assert.equal(await price.inputValue(), '500');
    }

    async function placeCard(work) {
      await card(work).waitFor();
      await card(work).evaluate(element => window.scrollTo(0, window.scrollY + element.getBoundingClientRect().top - 120));
      await page.waitForFunction(() => window.scrollY > 0);
      return card(work).evaluate(element => element.getBoundingClientRect().top);
    }

    async function openDetails(work) {
      const top = await placeCard(work);
      await card(work).getByRole('button', {name: 'Details ansehen', exact: true}).click();
      await dialog.getByRole('heading', {name: work.title, exact: true}).waitFor();
      assert.equal(await statistics(dialog).count(), 0);
      const [button, close, book] = await Promise.all([
        back.boundingBox(), dialog.getByRole('button', {name: 'Schließen', exact: true}).boundingBox(), dialog.boundingBox()
      ]);
      assert.ok(button.x >= book.x && close.x + close.width <= book.x + book.width + 1);
      assert.ok(Math.abs(close.x - (button.x + button.width) - 10 * close.width / 44) <= 1);
      assert.ok(Math.abs(button.y - close.y) <= 1);
      assert.ok(Math.abs(book.width / book.height - 1336 / 928) < .01);
      assert.ok(book.x >= 0 && book.y >= 0 && book.x + book.width <= width + 1);
      {
        assert.ok(button.x >= book.x + book.width / 2);
        const layout = await dialog.evaluate(element => {
          const selectors = ['.book-toolbar', 'vag-artwork-image-viewer', '.book-detail-panel', '.book-close-action'];
          const measure = () => selectors.map(selector => {
            const {x, y, width, height} = element.querySelector(selector).getBoundingClientRect();
            return {x, y, width, height};
          });
          const action = element.querySelector('.artwork-overview-action');
          const visible = measure();
          action.style.display = 'none';
          const hidden = measure();
          action.style.display = '';
          return {visible, hidden};
        });
        assert.deepEqual(layout.visible, layout.hidden, 'Vorhandenes Buchlayout bleibt erhalten');
      }
      return top;
    }

    async function returnToCard(work, top, path) {
      const reads = catalogReads.length;
      const stats = statisticsReads;
      await back.click();
      await dialog.waitFor({state: 'detached'});
      await page.waitForFunction(id => document.activeElement?.getAttribute('data-artwork-id') === String(id), work.artworkId);
      await page.waitForURL(new RegExp('#/' + path + '$'));
      const actual = await card(work).evaluate(element => element.getBoundingClientRect().top);
      assert.ok(Math.abs(top - actual) <= 2, `Werkposition ${role}: ${actual}, erwartet ${top}`);
      assert.equal(catalogReads.length, reads);
      assert.equal(statisticsReads, stats);
      await expectFilters();
    }

    try {
      await page.goto(new URL(artistGallery ? '/#/artists' : '/#/artworks', app).href);
      if (role !== 'visitor') await page.locator('.navbar-username').waitFor();
      if (artistGallery) {
        await page.locator(`.artist-grid > article[data-artist-id="${artists[0].artistId}"]`)
          .getByRole('button', {name: 'Kunstwerke ansehen', exact: true}).click();
      }
      await card(target).waitFor();
      await setFilters();
      const selected = card(target).getByRole('button', {name: 'Mieten', exact: true});
      if (staff) await statistics(card(target)).waitFor();
      else {
        await selected.click();
        await selected.and(page.locator('[aria-pressed="true"]')).waitFor();
      }
      const originalTop = await openDetails(target);
      const position = dialog.locator('.image-position');
      const next = dialog.getByRole('button', {name: 'Nächstes Bild', exact: true});
      const count = role === 'customer' ? 5 : 4;
      await dialog.getByText(`Bild 1 von ${count}`, {exact: true}).waitFor();
      for (const url of additional) {
        await next.click();
        assert.equal(await dialog.locator('.artwork-room-frame').count(), 0);
        assert.equal(await dialog.locator('.image-viewport img').getAttribute('src'), url);
      }
      await next.click();
      const frame = dialog.locator('.artwork-room-frame');
      await frame.waitFor();
      await frame.evaluate(image => image.decode());
      assert.equal(await position.innerText(), `Bild 4 von ${count}`);
      assert.equal(await frame.getAttribute('src'), await card(target).locator('.image-button img').getAttribute('src'));
      const placement = await frame.evaluate(image => {
        const room = image.closest('.room').getBoundingClientRect();
        const box = image.getBoundingClientRect();
        return {
          width: box.width / room.width, height: box.height / room.height,
          centerX: (box.x + box.width / 2 - room.x) / room.width,
          centerY: (box.y + box.height / 2 - room.y) / room.height,
          border: getComputedStyle(image).borderTopStyle
        };
      });
      assert.equal(placement.border, 'solid');
      assert.ok(Math.abs(placement.width - 80 * 2.5 / 784) < .002);
      assert.ok(Math.abs(placement.height - 60 * 2.5 / 557) < .002);
      assert.ok(Math.abs(placement.centerX - 388 / 784) < .002);
      assert.ok(Math.abs(placement.centerY - 190 / 557) < .002);
      await dialog.locator('.image-viewport').press('+');
      assert.match(await dialog.locator('.room').evaluate(room => room.style.transform), /scale\(1\.25\)/);
      if (role === 'customer') {
        await next.click();
        await dialog.getByRole('button', {name: 'Bild hochladen', exact: true}).waitFor();
        assert.equal(await position.innerText(), 'Bild 5 von 5');
      }
      await next.click();
      assert.equal(await position.innerText(), `Bild 1 von ${count}`);
      assert.equal(await dialog.locator('.image-viewport img').getAttribute('src'), target.imageDtoList.imageUrl);
      await returnToCard(target, originalTop, 'artworks');
      assert.equal(await cards.count(), artistGallery ? 20 : 26);
      assert.equal(await page.locator('main').getByRole('button', {name: 'Zum Künstler', exact: true}).count(), artistGallery ? 1 : 0);
      if (staff) assert.equal(await statistics(card(target)).isVisible(), true);
      else assert.equal(await selected.getAttribute('aria-pressed'), 'true');

      if (role === 'customer') {
        await page.goto(new URL('/#/favorites', app).href);
        await card(target).waitFor();
        await setFilters();
        await returnToCard(nextWork, await openDetails(nextWork), 'favorites');
        const reads = catalogReads.length;
        await openDetails(target);
        const scroll = await page.evaluate(() => window.scrollY);
        const heart = dialog.getByRole('button', {name: 'Favorit', exact: true});
        await heart.click();
        await heart.and(page.locator('[aria-pressed="false"]')).waitFor();
        await card(target).waitFor({state: 'detached'});
        await back.click();
        await dialog.waitFor({state: 'detached'});
        await expectFilters();
        assert.equal(await cards.count(), 19);
        assert.equal(catalogReads.length, reads);
        assert.equal(await page.evaluate(() => location.hash), '#/favorites');
        assert.ok(Math.abs(await page.evaluate(() => window.scrollY) - scroll) <= 2);
        assert.equal(await page.locator('.navbar-cart-count').textContent(), '1');
      }
      assert.deepEqual(pageErrors, []);
      console.log(`Edge ${role}, ${width}px: Werkposition, Auswahl, Filter und Buch ohne Statistik geprüft.`);
    } finally {
      await page.close();
    }
  }
} finally {
  await browser.close();
}
