import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const collection = '/api/customer/artwork-interactions';
const statistics = '/api/staff/artwork-statistics';
const firstArtwork = {artworkId: 7, availabilityStatus: 'BOTH', title: 'Statistik-Testwerk', ratingAverage: 4.8, ratingCount: 9};
const secondArtwork = {artworkId: 8, title: 'Werk ohne Interaktionen'};
const fixture = [firstArtwork, secondArtwork];
const accounts = Object.fromEntries(
  [['first', 'CUSTOMER'], ['second', 'CUSTOMER'], ['administrator', 'ADMIN'], ['employee', 'EMPLOYEE']]
    .map(([username, role]) => [username, {username, token: username, roles: [{authority: 'ROLE_' + role}]}])
);
const states = {first: new Map(), second: new Map()};
let viewRequests = 0;
const statisticsRequests = [];
const pageErrors = [];
const browser = await chromium.launch({channel: 'msedge', headless: true});
try {
  const page = await browser.newPage({locale: 'de-AT', viewport: {width: 1380, height: 900}});
  page.on('pageerror', error => pageErrors.push(error.message));
  await page.route('**/api/**', async route => {
    const request = route.request();
    const {pathname} = new URL(request.url());
    const account = request.headers().authorization?.replace('Bearer ', '');
    if (pathname === '/api/public/login') {
      return route.fulfill({json: accounts[request.postDataJSON().username]});
    }
    if (pathname === '/api/me') return route.fulfill({json: accounts[account]});
    if (pathname === '/api/public/artworks') return route.fulfill({json: fixture});
    if (pathname === '/api/logout') return route.fulfill({status: 204});
    if (pathname === statistics) {
      assert(['administrator', 'employee'].includes(account));
      assert.equal(request.method(), 'GET');
      statisticsRequests.push(account);
      return route.fulfill({json: [
        {...firstArtwork, average: 4.6, ratingCount: 25, favorites: 30, viewers: 50},
        {...secondArtwork, average: null, ratingCount: 0, favorites: 0, viewers: 0}
      ]});
    }
    if (pathname === collection || pathname.startsWith(collection + '/')) {
      const personal = states[account];
      assert(personal, 'Customer requests must use their own account token');
      if (pathname === collection) return route.fulfill({json: [...personal.values()]});
      const [, id, action] = pathname.slice(collection.length).split('/');
      const artworkId = Number(id);
      const entry = personal.get(artworkId) ?? {artworkId, stars: null, favorite: false};
      if (action === 'view') viewRequests++;
      else if (action === 'favorite') entry.favorite = request.postDataJSON().favorite;
      else if (action === 'rating') entry.stars = request.postDataJSON().stars;
      personal.set(artworkId, entry);
      return route.fulfill({status: 204});
    }
    assert(!pathname.endsWith('/rating'), 'A signed-in Customer must not submit anonymous ratings');
    return route.fulfill({json: []});
  });

  const nav = page.getByRole('navigation', {name: 'Hauptnavigation'});
  const artworkCard = artwork => page.getByRole('article')
    .filter({has: page.getByRole('heading', {name: artwork.title, exact: true})});
  const card = artworkCard(firstArtwork);
  const rating = (scope, value) => scope.getByRole('button', {name: value + ' Sterne', exact: true});
  const heart = scope => scope.getByRole('button', {name: 'Favorit', exact: true});
  const dialog = page.getByRole('dialog', {name: 'Werkdetails', exact: true});
  const staffStatistics = scope => scope.getByRole('region', {name: 'Kunstwerkstatistik'});
  const openDetails = () => card.getByRole('button', {name: 'Details ansehen', exact: true}).click();
  const closeDetails = () => dialog.getByRole('button', {name: 'Schließen', exact: true}).click();
  const waitPressed = (locator, pressed) => locator.and(page.locator(`[aria-pressed="${pressed}"]`)).waitFor();

  async function login(username) {
    await nav.getByRole('link', {name: 'Anmelden', exact: true}).click();
    await page.getByLabel('Benutzername', {exact: true}).fill(username);
    await page.getByLabel('Passwort', {exact: true}).fill('fixture-password');
    await page.getByRole('button', {name: 'Anmelden', exact: true}).click();
    await page.waitForURL(/#\/(artworks|dashboard)$/);
  }

  async function signOutCustomer() {
    await nav.getByLabel('Konto', {exact: true}).click();
    await nav.getByRole('button', {name: 'Abmelden', exact: true}).click();
    await nav.getByRole('link', {name: 'Anmelden', exact: true}).waitFor();
  }

  async function checkStatistics(scope) {
    const panel = staffStatistics(scope);
    await panel.getByText('4,6 / 5', {exact: true}).waitFor();
    for (const value of ['25', '30', '50', '60 %']) {
      assert.equal(await panel.getByText(value, {exact: true}).isVisible(), true);
    }
    const progress = panel.getByRole('progressbar', {name: 'Favoritenquote'});
    assert.equal(await progress.getAttribute('value'), '60');
    assert.equal(await panel.locator('.filled-stars').evaluate(stars => parseFloat(stars.style.inlineSize)), 92);
    assert.equal(await panel.evaluate(element => element.scrollWidth <= element.clientWidth), true);
    const labels = await panel.locator('dt').evaluateAll(elements => elements.map(label => {
      const bounds = label.getBoundingClientRect();
      const text = label.firstChild;
      const range = document.createRange();
      const brokenWords = Array.from(text.textContent.matchAll(/\S+/g), word => {
        range.setStart(text, word.index);
        range.setEnd(text, word.index + word[0].length);
        const [box, secondLine] = range.getClientRects();
        return !box || secondLine || box.left < bounds.left - 1 || box.right > bounds.right + 1
          ? word[0]
          : null;
      }).filter(Boolean);
      return {fontSize: parseFloat(getComputedStyle(label).fontSize), brokenWords};
    }));
    assert.equal(labels.length, 4);
    assert.equal(new Set(labels.map(label => label.fontSize)).size, 1);
    assert(labels[0].fontSize <= 10);
    assert.deepEqual(labels.flatMap(label => label.brokenWords), [],
      `Beschriftungen bei ${page.viewportSize().width} px in ${await scope.getAttribute('class')}`);
    assert.equal(await scope.locator('vag-artwork-rating, vag-artwork-favorite').count(), 0);
    assert.equal(await panel.getByRole('button').count(), 0);
  }

  await page.goto(new URL('/#/artworks', app).href);
  await login('first');
  await waitPressed(heart(card), false);
  assert.equal(await card.locator('vag-artwork-rating button').allTextContents().then(stars => stars.join('').trim()), '☆☆☆☆☆');
  await openDetails();
  await dialog.waitFor();
  assert.equal(await staffStatistics(dialog).count(), 0);
  await rating(dialog, 4).click();
  await waitPressed(rating(dialog, 4), true);
  await closeDetails();
  await waitPressed(rating(card, 4), true);
  await heart(card).click();
  await waitPressed(heart(card), true);
  await openDetails();
  await waitPressed(heart(dialog), true);
  await closeDetails();
  assert.equal(viewRequests, 1);
  await nav.getByRole('link', {name: 'Favoriten', exact: true}).click();
  await card.waitFor();
  await page.reload();
  await waitPressed(rating(card, 4), true);
  await waitPressed(heart(card), true);
  await signOutCustomer();

  await login('second');
  await waitPressed(rating(card, 4), false);
  await waitPressed(heart(card), false);
  await nav.getByRole('link', {name: 'Favoriten', exact: true}).click();
  await page.getByText('Keine passenden Favoriten vorhanden.', {exact: true}).waitFor();
  assert.equal(await staffStatistics(page).count(), 0);
  assert.deepEqual(statisticsRequests, []);
  await signOutCustomer();

  for (const [account, widths] of [['administrator', [1920, 1001, 960]], ['employee', [1440, 1115, 390, 320]]]) {
    await page.setViewportSize({width: widths[0], height: 900});
    const previousRequests = statisticsRequests.length;
    await login(account);
    await page.getByRole('heading', {name: 'Dashboard', exact: true}).waitFor();
    assert.equal(await staffStatistics(page).count(), 0);
    assert.equal(statisticsRequests.length, previousRequests);

    await nav.getByRole('link', {name: 'Kunstwerke', exact: true}).click();
    for (const width of widths) {
      await page.setViewportSize({width, height: 900});
      await checkStatistics(card);
      await openDetails();
      await dialog.getByRole('heading', {name: firstArtwork.title, exact: true}).waitFor();
      assert.equal(await staffStatistics(dialog).count(), 0);
      assert.equal(await dialog.locator('vag-artwork-rating, vag-artwork-favorite').count(), 0);
      await closeDetails();
    }
    const empty = staffStatistics(artworkCard(secondArtwork));
    assert.equal(await empty.getByText('–', {exact: true}).count(), 2);
    assert.equal(await empty.getByRole('progressbar').count(), 0);

    assert.deepEqual(statisticsRequests.slice(previousRequests), [account]);
    assert.equal(viewRequests, 1);
    await nav.getByRole('link', {name: 'Dashboard', exact: true}).click();
    assert.equal(await staffStatistics(page).count(), 0);
    await nav.getByRole('button', {name: 'Abmelden und zur Startseite', exact: true}).click();
    await nav.getByRole('link', {name: 'Anmelden', exact: true}).waitFor();
  }
  // A fast public catalogue must not show guest controls while /me is still pending.
  await page.evaluate(() => sessionStorage.setItem('vag-token', 'employee'));
  let release;
  const delayed = new Promise(resolve => { release = resolve; });
  await page.route('**/api/me', async route => {
    await delayed;
    await route.fulfill({json: {...accounts.employee, roles: ['EMPLOYEE', 'CUSTOMER']}});
  });
  await page.goto(new URL('/#/artworks', app).href);
  await page.reload();
  await page.getByText('Anmeldung wird geprüft …').waitFor();
  assert.equal(await page.locator('vag-artwork-rating, vag-artwork-favorite, .gallery-acquire').count(), 0);
  release();
  await checkStatistics(card);
  assert.equal(await card.getByRole('button', {name: 'Kaufen'}).isDisabled(), true);
  assert.equal(await page.locator('vag-artwork-rating, vag-artwork-favorite, .gallery-acquire').count(), 0);
  await page.goto(new URL('/#/orders', app).href);
  await page.waitForURL('**/#/staff-orders');
  await page.getByRole('heading', {name: 'Abholungen & Rückgaben'}).waitFor();
  assert.deepEqual(pageErrors, []);
  console.log('Edge: persönliche Kundenreaktionen und Werkstatistik auf den Galeriekarten bei 1920, 1001, 960, 390 und 320 px geprüft. Werkbücher ohne Statistik.');
} finally {
  await browser.close();
}
