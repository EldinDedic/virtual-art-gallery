import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:18086');
assert.equal(app.protocol, 'http:');
assert(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const artworks = Array.from({length: 24}, (_, index) => ({artworkId: index + 1, title: 'Testwerk ' + (index + 1)}));
const artists = Array.from({length: 24}, (_, index) => ({artistId: index + 1, fullName: 'Testkünstler ' + (index + 1)}));
const browser = await chromium.launch({channel: 'msedge', headless: true});
try {
  async function visit(page, route) {
    await page.goto(new URL('/#/' + route, app).href);
    await page.locator('article').first().waitFor();
    await page.evaluate(() => window.scrollTo(0, 0));
    await page.waitForFunction(() => window.scrollY === 0);
  }

  async function stubCatalog(page) {
    await page.route('**/api/**', route => {
      const {pathname} = new URL(route.request().url());
      const fixture = pathname === '/api/public/artists' ? artists : artworks;
      return route.fulfill({json: fixture});
    });
  }

  const desktop = await browser.newPage({viewport: {width: 1440, height: 900}});
  await stubCatalog(desktop);
  const nav = desktop.getByRole('navigation', {name: 'Hauptnavigation'});

  for (const route of ['artworks', 'artists']) {
    await desktop.mouse.move(700, 500);
    await visit(desktop, route);
    assert.equal((await nav.boundingBox()).y, 0);

    await desktop.evaluate(() => window.scrollTo(0, 25));
    await desktop.waitForFunction(() => document.querySelector('.navbar').getBoundingClientRect().top === -25);
    await desktop.evaluate(() => window.scrollTo(0, 500));
    await desktop.waitForFunction(() => window.scrollY === 500
      && document.querySelector('.navbar').getBoundingClientRect().bottom <= 0.5);

    await desktop.mouse.move(700, 3);
    await desktop.waitForFunction(() => Math.abs(document.querySelector('.navbar').getBoundingClientRect().top) < 0.5);
    assert.equal(await desktop.evaluate(() => window.scrollY), 500);
    assert.equal(await nav.getByRole('link', {name: 'Künstler', exact: true}).evaluate(link =>
      link.contains(document.elementFromPoint(link.getBoundingClientRect().left + 3, 32))), true);

    await desktop.mouse.move(700, 500);
    await desktop.waitForFunction(() => document.querySelector('.navbar').getBoundingClientRect().bottom <= 0.5);
    assert.equal(await desktop.evaluate(() => window.scrollY), 500);
  }

  await desktop.mouse.move(700, 3);
  await desktop.waitForFunction(() => Math.abs(document.querySelector('.navbar').getBoundingClientRect().top) < 0.5);
  await nav.getByRole('link', {name: 'Galerie', exact: true}).click();
  await desktop.waitForURL('**/#/artworks');
  await desktop.mouse.move(700, 500);
  await nav.getByRole('link', {name: 'Künstler', exact: true}).focus();
  await desktop.keyboard.press('Tab');
  assert.equal(await nav.getByRole('link', {name: 'Kunstnews', exact: true}).evaluate(
    link => link === document.activeElement), true);
  await desktop.waitForFunction(() => document.querySelector('.navbar').getBoundingClientRect().bottom > 40);

  await desktop.goto(new URL('/#/home', app).href);
  await desktop.getByRole('heading', {name: 'Virtual Art Gallery'}).waitFor();
  assert.equal(await desktop.locator('header').evaluate(el => getComputedStyle(el).position), 'static');

  const mobile = await browser.newPage({viewport: {width: 390, height: 800}, hasTouch: true, isMobile: true});
  await stubCatalog(mobile);
  for (const route of ['artworks', 'artists']) {
    await visit(mobile, route);
    await mobile.evaluate(() => window.scrollTo(0, 500));
    await mobile.mouse.move(190, 3);
    assert(await mobile.evaluate(() => document.querySelector('.navbar').getBoundingClientRect().bottom < 0));
    assert.equal(await mobile.locator('header').evaluate(el => getComputedStyle(el).position), 'static');
  }

  console.log('Edge: Einblenden, Ausblenden, Navigation, Tastatur und Touch-Ansicht geprüft.');
} finally {
  await browser.close();
}
