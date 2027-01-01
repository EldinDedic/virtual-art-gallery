import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const artworks = Array.from({length: 24}, (_, index) => ({
  artworkId: index + 1, title: 'Testwerk ' + (index + 1),
  availabilityStatus: ['BOTH', 'RENTING', 'BUYING'][index % 3]
}));
const artists = Array.from({length: 24}, (_, index) => ({artistId: index + 1, fullName: 'Testkünstler ' + (index + 1)}));
const sessionUsername = 'Testkonto-' + 'langer-benutzername-'.repeat(6);
const buttonBackground = 'rgb(205, 193, 224)';
const standardHover = 'rgb(40, 91, 154)';
const artistHover = 'rgb(218, 129, 68)';
const deleteBackground = 'rgb(209, 146, 156)';
const deleteHover = 'rgb(163, 38, 57)';
const browser = await chromium.launch({channel: 'msedge', headless: true});
try {
  async function visit(page, route) {
    await page.goto(new URL('/#/' + route, app).href);
    await page.locator('article').first().waitFor();
    await page.evaluate(() => window.scrollTo(0, 0));
    await page.waitForFunction(() => window.scrollY === 0);
  }

  async function stubCatalog(page, role = null, username = sessionUsername) {
    if (role) await page.addInitScript(() => sessionStorage.setItem('vag-token', 'fixture-session'));
    await page.route('**/api/**', route => {
      const {pathname} = new URL(route.request().url());
      if (pathname === '/api/public/access-policy') return route.fulfill({json: {registrationAllowed:true, accounts:[]}});
      if (pathname === '/api/public/artists') return route.fulfill({json: artists});
      if (pathname === '/api/public/artworks') return route.fulfill({json: artworks});
      if (pathname === '/api/me') {
        return route.fulfill({json: {username, roles: [{authority: 'ROLE_' + role}]}});
      }
      if (pathname === '/api/profile') return route.fulfill({json: {email: 'fixture@example.test'}});
      if (pathname === '/api/staff/orders') {
        return route.fulfill({json: [{id: 1, date: '2026-12-01', status: 'PAID', items: [], total: 0}]});
      }
      if (pathname === '/api/staff/news') {
        return route.fulfill({json: [{id: 1, title: 'Testmeldung', content: 'Beispieltext', published: true}]});
      }
      if (pathname === '/api/admin/accounts') {
        return route.fulfill({json: [{id: 1, username: 'testkunde', email: 'testkunde@example.test',
          roles: ['CUSTOMER'], unlocked: true, activationPending: false}]});
      }
      if (pathname === '/api/staff/artwork-statistics') {
        return route.fulfill({json: artworks.map(({artworkId}) =>
          ({artworkId, average: null, ratingCount: 0, favorites: 0, viewers: 0}))});
      }
      return route.fulfill({json: []});
    });
  }

  async function checkNavigationTargets(page, expectedRoutes) {
    const navigation = page.getByRole('navigation', {name: 'Hauptnavigation'});
    const routes = await navigation.locator('a[href^="#/"]').evaluateAll(
      links => links.map(link => link.getAttribute('href').slice(2)));
    assert.deepEqual(new Set(routes), new Set(expectedRoutes));
    for (const route of routes) {
      await page.mouse.move(700, 250);
      await page.goto(new URL('/#/' + route, app).href);
      await page.locator('header.reveal-navigation').waitFor();
      await page.waitForURL('**/#/' + route);
      const position = await page.evaluate(() => {
        if (document.activeElement instanceof HTMLElement) document.activeElement.blur();
        window.scrollTo(0, document.documentElement.scrollHeight);
        return window.scrollY;
      });
      assert(position > 65, route);
      await page.waitForFunction(() => document.querySelector('.navbar').getBoundingClientRect().bottom <= 0.5, null, {timeout: 8000})
        .catch(error => { throw new Error('Navigation blieb sichtbar auf ' + route, {cause: error}); });
      await page.mouse.move(700, 3);
      await page.waitForFunction(() => Math.abs(document.querySelector('.navbar').getBoundingClientRect().top) < 0.5);
      assert.equal(await page.evaluate(() => window.scrollY), position, route);
    }
  }

  async function assertActionRow(card, selector, texts, reference = '.gallery-card-content') {
    const area = await card.locator(reference).boundingBox();
    const controls = card.locator(selector);
    assert.deepEqual(await controls.allTextContents(), texts);
    for (const [index, control] of (await controls.all()).entries()) {
      const bounds = await control.boundingBox();
      const expectedWidth = area.width / texts.length;
      assert(Math.abs(bounds.width - expectedWidth) <= 1, texts[index]);
      assert(Math.abs(bounds.x - (area.x + index * expectedWidth)) <= 1, texts[index]);
    }
  }

  async function assertButtonColors(button, normal = buttonBackground, hover = standardHover) {
    const color = () => button.evaluate(element => getComputedStyle(element).backgroundColor);
    await button.page().mouse.move(0, 120);
    assert.equal(await color(), normal);
    await button.hover();
    assert.equal(await color(), hover);
    await button.page().mouse.move(0, 120);
    assert.equal(await color(), normal);
  }

  async function assertStaffLinkSpacing(navigation, width, singleRow = false) {
    const links = await navigation.locator('.navbar-links a').evaluateAll(elements => elements.map(element => {
      const {top, left, right} = element.getBoundingClientRect();
      return {top, left, right};
    }));
    const rows = new Map();
    for (const link of links) {
      assert(link.left >= 0 && link.right <= width);
      const row = rows.get(Math.round(link.top)) ?? [];
      row.push(link);
      rows.set(Math.round(link.top), row);
    }
    if (singleRow) assert.equal(rows.size, 1);
    for (const row of rows.values()) {
      const gaps = row.slice(1).map((link, index) => link.left - row[index].right);
      if (gaps.length > 1) assert(Math.max(...gaps) - Math.min(...gaps) <= 1.5);
    }
  }

  const desktop = await browser.newPage({viewport: {width: 1440, height: 900}});
  await stubCatalog(desktop);
  const nav = desktop.getByRole('navigation', {name: 'Hauptnavigation'});

  await desktop.goto(new URL('/#/home', app).href);
  assert.equal(await nav.locator('.navbar-username').count(), 0);
  await assertButtonColors(desktop.getByRole('link', {name: 'Zur Galerie', exact: true}), buttonBackground, standardHover);
  await desktop.getByRole('textbox', {name: 'Newsletter abonnieren'}).fill('layout@example.test');
  await assertButtonColors(desktop.getByRole('button', {name: 'Abonnieren', exact: true}), buttonBackground, standardHover);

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

  await desktop.goto(new URL('/#/register', app).href);
  await desktop.getByRole('heading', {name: 'Registrieren'}).waitFor();
  assert.equal(await desktop.locator('header').evaluate(el => getComputedStyle(el).position), 'static');

  const publicRoutes = ['home', 'artworks', 'artists', 'news', 'contact', 'favorites'];
  const staffRoutes = ['dashboard', 'artworks', 'artists', 'staff-orders', 'staff-news', 'newsletters', 'profile'];
  await desktop.setViewportSize({width: 1440, height: 360});
  await checkNavigationTargets(desktop, [...publicRoutes, 'login']);

  for (const [role, readyLink, routes] of [
    ['CUSTOMER', 'Galerie', [...publicRoutes, 'checkout', 'profile', 'orders']],
    ['EMPLOYEE', 'Dashboard', staffRoutes],
    ['ADMIN', 'Konten', [...staffRoutes, 'accounts']]
  ]) {
    const page = await browser.newPage({viewport: {width: 1440, height: 360}});
    await stubCatalog(page, role);
    await visit(page, 'artworks');
    const roleNav = page.getByRole('navigation');
    await roleNav.getByRole('link', {name: readyLink, exact: true}).waitFor();
    assert.equal(await roleNav.locator('.navbar-links').getByRole('link', {name:'Meine Bestellungen', exact:true}).count(),
      role === 'CUSTOMER' ? 1 : 0);
    await page.locator('.navbar-account').waitFor();
    const name = roleNav.locator('.navbar-username');
    await name.waitFor();
    assert.equal(await name.textContent(), sessionUsername);
    assert.equal(await name.getAttribute('title'), sessionUsername);
    const icon = role === 'CUSTOMER' ? roleNav.getByRole('link', {name: 'Favoriten', exact: true})
      : roleNav.locator('.navbar-account summary');
    for (const width of [1440, 952, 800, 320]) {
      await page.setViewportSize({width, height: 360});
      const nameBox = await name.boundingBox();
      const iconBox = await icon.boundingBox();
      const gap = iconBox.x - (nameBox.x + nameBox.width);
      assert(Math.abs(gap - 14) <= 1);
      const glyph = await icon.locator('.navbar-icon').boundingBox();
      assert(Math.abs(glyph.x - (nameBox.x + nameBox.width) - 21) <= 1);
      assert(iconBox.x + iconBox.width <= width);
      assert(Math.abs(nameBox.y + nameBox.height / 2 - iconBox.y - iconBox.height / 2) <= 1);
      if (role !== 'CUSTOMER') await assertStaffLinkSpacing(roleNav, width);
    }
    await page.setViewportSize({width: 1440, height: 360});
    await checkNavigationTargets(page, routes);

    if (role !== 'CUSTOMER') {
      await page.goto(new URL('/#/dashboard', app).href);
      await assertButtonColors(page.getByRole('link', {name: 'Kunstwerke verwalten', exact: true}), buttonBackground, standardHover);
      assert.equal(await page.locator('main').getByRole('link', {name: 'Mein Profil', exact: true}).count(), 0);
      assert.equal(await page.locator('main').getByRole('button', {name: 'Abmelden', exact: true}).count(), 0);
    }
    if (role === 'ADMIN') {
      await page.goto(new URL('/#/staff-orders', app).href);
      await assertButtonColors(page.getByRole('button', {name: 'Stornieren', exact: true}), buttonBackground, standardHover);
      await page.goto(new URL('/#/staff-news', app).href);
      await assertButtonColors(page.getByRole('button', {name: 'Meldung erstellen', exact: true}), buttonBackground, standardHover);
      await assertButtonColors(page.getByRole('button', {name: 'Löschen', exact: true}), deleteBackground, deleteHover);
      await page.goto(new URL('/#/newsletters', app).href);
      await assertButtonColors(page.getByRole('button', {name: 'Newsletter erstellen', exact: true}), buttonBackground, standardHover);
      await page.goto(new URL('/#/accounts', app).href);
      await assertButtonColors(page.getByRole('button', {name: 'Kunde anlegen', exact: true}), buttonBackground, standardHover);
      await assertButtonColors(page.getByRole('button', {name: 'Löschen', exact: true}), deleteBackground, deleteHover);
    }

    for (const width of [1440, 390]) {
      await page.setViewportSize({width, height: 900});
      await page.mouse.move(0, 500);
      await visit(page, 'artworks');
      const first = page.locator('.artwork-card').first();
      if (role !== 'CUSTOMER') {
        await assertButtonColors(page.getByRole('button', {name: 'Kunstwerk anlegen', exact: true}), buttonBackground, standardHover);
        await first.getByRole('region', {name: 'Kunstwerkstatistik'}).waitFor();
        await assertActionRow(first, '.actions button', ['Bearbeiten', 'Löschen'], '.artwork-card-statistics');
        await assertButtonColors(first.getByRole('button', {name: 'Bearbeiten'}));
        await assertButtonColors(first.getByRole('button', {name: 'Löschen'}), deleteBackground, deleteHover);
      }
      if (role !== 'ADMIN') {
        await assertActionRow(first, '.artwork-card-options button', ['Mieten', 'Kaufen']);
        if (role === 'EMPLOYEE') {
          assert.equal(await first.getByRole('button', {name: 'Mieten'}).isDisabled(), true);
          assert.equal(await first.getByRole('button', {name: 'Kaufen'}).isDisabled(), true);
          assert.equal(await page.locator('vag-artwork-rating, vag-artwork-favorite, .gallery-acquire').count(), 0);
          await roleNav.getByRole('link', {name: 'Abholungen & Rückgaben'}).waitFor();
        } else {
          await assertButtonColors(first.getByRole('button', {name: 'Mieten'}));
          await assertButtonColors(first.getByRole('button', {name: 'Kaufen'}));
        }
        await assertActionRow(page.locator('.artwork-card').nth(1), '.artwork-card-options button', ['Mieten']);
        await assertActionRow(page.locator('.artwork-card').nth(2), '.artwork-card-options button', ['Kaufen']);
      }
      await visit(page, 'artists');
      if (role !== 'CUSTOMER') {
        await assertButtonColors(page.getByRole('button', {name: 'Künstler anlegen', exact: true}), buttonBackground, artistHover);
      }
      const artist = page.locator('.artist-grid article').first();
      await assertActionRow(artist, '.artist-works-button', ['Kunstwerke ansehen']);
      await assertButtonColors(artist.getByRole('button', {name: 'Kunstwerke ansehen'}), buttonBackground, artistHover);
      if (role !== 'CUSTOMER') {
        await assertActionRow(artist, '.actions button', ['Bearbeiten', 'Löschen']);
        await assertButtonColors(artist.getByRole('button', {name: 'Bearbeiten', exact: true}), buttonBackground, artistHover);
        await assertButtonColors(artist.getByRole('button', {name: 'Löschen', exact: true}), deleteBackground, deleteHover);
      }
    }
    const accountMenu = roleNav.locator('.navbar-account');
    const accountTrigger = accountMenu.locator('summary');
    await accountTrigger.click();
    await accountMenu.getByRole('button', {name: 'Abmelden', exact: true}).waitFor();
    assert.equal(await accountMenu.getByRole('link', {name: 'Mein Profil', exact: true}).count(), 1);
    assert.equal(await accountMenu.getByRole('link', {name: 'Meine Bestellungen', exact: true}).count(), role === 'CUSTOMER' ? 1 : 0);
    await accountTrigger.press('Escape');
    assert.equal(await accountMenu.evaluate(menu => menu.open), false);
    await accountTrigger.click();
    const signOutRequest = page.waitForRequest(request => new URL(request.url()).pathname === '/api/logout'
      && request.method() === 'POST');
    await accountMenu.getByRole('button', {name: 'Abmelden', exact: true}).click();
    await signOutRequest;
    await page.waitForURL('**/#/artworks');
    await roleNav.getByRole('link', {name: 'Anmelden', exact: true}).waitFor();
    assert.equal(await page.evaluate(() => sessionStorage.getItem('vag-token')), null);
    assert.equal(await roleNav.locator('.navbar-username').count(), 0);
    await page.close();
  }

  const adminHome = await browser.newPage({viewport: {width: 952, height: 700}});
  await stubCatalog(adminHome, 'ADMIN', 'admin');
  await adminHome.goto(new URL('/#/dashboard', app).href);
  const adminNav = adminHome.getByRole('navigation', {name: 'Hauptnavigation'});
  await adminNav.getByRole('link', {name: 'Konten', exact: true}).waitFor();
  await assertStaffLinkSpacing(adminNav, 952, true);
  assert.equal(await adminNav.locator('.navbar-username').textContent(), 'admin');
  await adminHome.close();

  const mobile = await browser.newPage({viewport: {width: 390, height: 800}, hasTouch: true, isMobile: true});
  await stubCatalog(mobile);
  for (const route of ['artworks', 'artists']) {
    await visit(mobile, route);
    await mobile.evaluate(() => window.scrollTo(0, 500));
    await mobile.mouse.move(190, 3);
    assert(await mobile.evaluate(() => document.querySelector('.navbar').getBoundingClientRect().bottom < 0));
    assert.equal(await mobile.locator('header').evaluate(el => getComputedStyle(el).position), 'static');
  }

  console.log('Edge: alle Navigationsziele pro Rolle und bündige Kartenbuttons geprüft.');
} finally {
  await browser.close();
}
