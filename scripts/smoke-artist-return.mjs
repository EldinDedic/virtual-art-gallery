import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert.ok(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const artists = Array.from({length: 20}, (_, index) => ({
  artistId: 100 + index * 3,
  fullName: index === 1 || index === 12 ? 'Gleichnamiger Testkünstler' : `Testkünstler ${index + 1}`,
  bio: 'Synthetischer Katalogeintrag',
  imageEntity: {imageUrl: '/vag-assets/fixture-artist-return.svg'}
}));
const target = artists[12];
const nextArtist = artists[13];
const emptyArtist = artists[15];
const works = [
  {artworkId: 7, artistId: target.artistId, artistName: target.fullName, title: 'Erstes Testwerk',
    description: 'Synthetisches Testwerk', availabilityStatus: 'BOTH', price: 250, rentPrice: 25},
  {artworkId: 8, artistId: target.artistId, artistName: target.fullName, title: 'Zweites Testwerk',
    description: 'Synthetisches Testwerk', availabilityStatus: 'RENTING', price: 300, rentPrice: 30},
  {artworkId: 9, artistId: nextArtist.artistId, artistName: nextArtist.fullName, title: 'Werk des nächsten Künstlers',
    description: 'Synthetisches Testwerk', availabilityStatus: 'BUYING', price: 200}
].map(work => ({...work, imageDtoList: {imageUrl: '/vag-assets/fixture-artist-return.svg'}}));

const browser = await chromium.launch({channel: 'msedge', headless: true});
try {
  for (const [role, width, fromBook] of [
    ['visitor', 1380, false], ['customer', 390, true], ['admin', 1000, true], ['employee', 900, false]
  ]) {
    const page = await browser.newPage({locale: 'de-AT', viewport: {width, height: 900}});
    const pageErrors = [];
    const filteredRequests = [];
    let artistListReads = 0;
    let delayNextArtistList;
    let releaseArtistList;
    page.on('pageerror', error => pageErrors.push(error));
    if (role !== 'visitor') {
      await page.addInitScript(token => sessionStorage.setItem('vag-token', token), `fixture-${role}-session`);
    }
    await page.route('**/vag-assets/fixture-artist-return.svg', route => route.fulfill({
      contentType: 'image/svg+xml',
      body: '<svg xmlns="http://www.w3.org/2000/svg" width="140" height="180"><rect width="140" height="180" fill="#75669F"/></svg>'
    }));
    await page.route('**/api/**', async route => {
      const {pathname, searchParams} = new URL(route.request().url());
      if (pathname === '/api/me') {
        return route.fulfill({json: {username: `fixture-${role}`, roles: [{authority: `ROLE_${role.toUpperCase()}`}]}});
      }
      if (pathname === '/api/public/artists') {
        artistListReads++;
        if (delayNextArtistList) {
          const delayed = delayNextArtistList;
          delayNextArtistList = undefined;
          await delayed;
        }
        return route.fulfill({json: artists});
      }
      if (/^\/api\/(?:public\/artists|admin\/artist-profiles)\/\d+$/.test(pathname)) {
        return route.fulfill({json: {bio: 'Synthetischer Steckbrief'}});
      }
      if (pathname === '/api/public/artworks') {
        const artistId = searchParams.get('artistId');
        if (artistId !== null) filteredRequests.push(Number(artistId));
        return route.fulfill({json: artistId === null ? works : works.filter(work => work.artistId === Number(artistId))});
      }
      if (pathname === '/api/public/artwork-bookings' || pathname.endsWith('/details')) {
        return route.fulfill({json: {}});
      }
      if (pathname.endsWith('/view')) return route.fulfill({status: 204});
      return route.fulfill({json: []});
    });

    const artistCard = artist => page.locator(`.artist-grid > article[data-artist-id="${artist.artistId}"]`);
    const artistBook = page.getByRole('dialog', {name: 'Künstlerdetails', exact: true});
    const artworks = page.locator('main article.artwork-card');
    const openBook = artist => artistCard(artist).getByRole('button', {name: 'Details ansehen', exact: true}).click();
    const showWorks = artistBook.getByRole('button', {name: 'Kunstwerke ansehen', exact: true});
    const back = artistBook.getByRole('button', {name: 'Zurück zur Künstlerübersicht', exact: true});
    const galleryArtist = page.locator('main').getByRole('button', {name: 'Zum Künstler', exact: true});

    const position = card => card.evaluate(element => element.getBoundingClientRect().top);
    async function placeCard(card) {
      await card.waitFor();
      await card.evaluate(element => window.scrollTo(0, window.scrollY + element.getBoundingClientRect().top - 120));
      await page.waitForFunction(() => window.scrollY > 0);
      return position(card);
    }

    async function expectReturn(artist, expectedTop) {
      await page.waitForURL('**/#/artists');
      await artistCard(artist).waitFor();
      await page.waitForFunction(id => document.activeElement?.getAttribute('data-artist-id') === String(id), artist.artistId);
      assert.equal(await artistBook.count(), 0);
      assert.equal(await page.locator('.artist-grid > article').count(), artists.length);
      assert.equal(await page.locator('main').getByRole('button', {name: 'Zum Künstler', exact: true}).count(), 0);
      const top = await position(artistCard(artist));
      if (expectedTop !== undefined) assert.ok(Math.abs(top - expectedTop) <= 2, `Position ${role}: ${top}, erwartet ${expectedTop}`);
      else assert.ok(top >= 0 && top < 300, `Zielkarte sichtbar: ${top}`);
      assert.ok(await page.evaluate(() => window.scrollY) > 0);
    }

    async function checkBookActions() {
      await artistBook.waitFor();
      assert.equal(await showWorks.isVisible(), true);
      assert.equal(await back.isVisible(), true);
      const close = artistBook.getByRole('button', {name: 'Schließen', exact: true});
      const [left, right, cross, book] = await Promise.all([
        showWorks.boundingBox(), back.boundingBox(), close.boundingBox(), artistBook.boundingBox()
      ]);
      assert.ok(right.x >= book.x && cross.x + cross.width <= book.x + book.width + 1);
      assert.ok(Math.abs(cross.x - right.x - right.width - 10 * cross.width / 44) <= 1, 'Rückkehr unmittelbar links vom Kreuz');
      assert.ok(Math.abs(right.y - cross.y) <= 1);
      assert.ok(Math.abs(book.width / book.height - 1336 / 928) < .01);
      assert.ok(book.x >= 0 && book.y >= 0 && book.x + book.width <= page.viewportSize().width + 1);
      {
        const fold = book.x + book.width / 2;
        assert.ok(left.x + left.width <= fold, 'Kunstwerke ansehen auf der linken Seite');
        assert.ok(right.x >= fold, 'Rückkehr auf der rechten Seite');
        assert.ok(Math.abs(left.y - cross.y) <= 1);
        assert.ok(Math.abs(right.height - cross.height) <= 1);
        const geometry = await artistBook.evaluate(dialog => {
          const button = dialog.querySelector('.artist-overview-action');
          const selectors = ['.book-toolbar', '.artist-portrait', '.book-detail-panel', '.book-close-action'];
          const measure = () => selectors.map(selector => {
            const {x, y, width, height} = dialog.querySelector(selector).getBoundingClientRect();
            return {x, y, width, height};
          });
          const withReturn = measure();
          const originalDisplay = button.style.display;
          button.style.display = 'none';
          const withoutReturn = measure();
          button.style.display = originalDisplay;
          return {withReturn, withoutReturn};
        });
        assert.deepEqual(geometry.withReturn, geometry.withoutReturn, 'Vorhandenes Buchlayout bleibt erhalten');
      }
    }

    try {
      await page.goto(new URL('/#/artists', app).href);
      if (role !== 'visitor') {
        await page.locator('.navbar-username').waitFor();
        assert.equal(await page.locator('.navbar-username').textContent(), `fixture-${role}`);
      }
      let originalTop = await placeCard(artistCard(target));
      if (fromBook) {
        await openBook(target);
        await checkBookActions();
        if (role === 'customer') {
          await page.setViewportSize({width: 320, height: 900});
          await checkBookActions();
          await page.setViewportSize({width, height: 900});
          originalTop = await position(artistCard(target));
        }
        await showWorks.click();
      } else {
        await artistCard(target).getByRole('button', {name: 'Kunstwerke ansehen', exact: true}).click();
      }
      await page.waitForURL('**/#/artworks');
      await galleryArtist.waitFor();
      await artworks.first().waitFor();
      assert.equal(await artworks.count(), 2);
      assert.deepEqual(filteredRequests, [target.artistId]);

      await galleryArtist.click();
      await artistBook.getByRole('heading', {name: target.fullName, exact: true}).waitFor();
      await checkBookActions();
      await artistBook.getByRole('button', {name: 'Schließen', exact: true}).click();
      assert.equal(await page.locator('.artist-grid').count(), 0);
      assert.equal(await artworks.count(), 2);
      await galleryArtist.click();
      await back.waitFor();

      delayNextArtistList = new Promise(resolve => releaseArtistList = resolve);
      await back.click();
      await page.waitForURL('**/#/artists');
      await page.getByText('Daten werden geladen …', {exact: true}).waitFor();
      assert.equal(await page.locator('.artist-grid > article').count(), 0);
      releaseArtistList();
      await expectReturn(target, originalTop);
      assert.equal(artistListReads, 2);

      if (width > 1000) {
        const scroll = await page.evaluate(() => window.scrollY);
        await page.mouse.move(width / 2, 3);
        await page.waitForFunction(() => Math.abs(document.querySelector('.navbar').getBoundingClientRect().top) < 1);
        assert.equal(await page.evaluate(() => window.scrollY), scroll);
        await page.mouse.move(width / 2, 150);
      }

      const nextTop = await placeCard(artistCard(nextArtist));
      await openBook(nextArtist);
      await checkBookActions();
      await back.click();
      await expectReturn(nextArtist, nextTop);
      assert.equal(artistListReads, 2);

      const emptyTop = await placeCard(artistCard(emptyArtist));
      await artistCard(emptyArtist).getByRole('button', {name: 'Kunstwerke ansehen', exact: true}).click();
      await page.getByText('Keine passenden Einträge vorhanden.', {exact: true}).waitFor();
      await galleryArtist.click();
      await artistBook.getByRole('heading', {name: emptyArtist.fullName, exact: true}).waitFor();
      await back.click();
      await expectReturn(emptyArtist, emptyTop);
      assert.deepEqual(filteredRequests, [target.artistId, emptyArtist.artistId]);

      await page.goto(new URL('/#/artworks', app).href);
      const work = artworks.filter({has: page.getByRole('heading', {name: works[0].title, exact: true})});
      await work.getByRole('button', {name: 'Details ansehen', exact: true}).click();
      const workBook = page.getByRole('dialog', {name: 'Werkdetails', exact: true});
      await workBook.getByRole('button', {name: 'Zum Künstler', exact: true}).click();
      await artistBook.getByRole('heading', {name: target.fullName, exact: true}).waitFor();
      await back.click();
      await expectReturn(target);
      assert.deepEqual(pageErrors, []);
      console.log(`Edge ${role}, ${width}px: Künstlerkarte, Reihenfolge, leere Werkgalerie und Rückkehr aus Werkdetails geprüft.`);
    } finally {
      releaseArtistList?.();
      await page.close();
    }
  }
} finally {
  await browser.close();
}
