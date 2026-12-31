import assert from 'node:assert/strict';
import {createRequire} from 'node:module';

const require = createRequire(import.meta.url);
const {chromium} = require(process.env.VAG_PLAYWRIGHT_PATH ?? 'playwright');
const app = new URL(process.argv[2] ?? 'http://127.0.0.1:2026');
assert.equal(app.protocol, 'http:');
assert(['127.0.0.1', 'localhost', '[::1]'].includes(app.hostname));

const artwork = {
  artworkId: 7, title: 'Vorgemerktes Testwerk', price: 42, rentPrice: 3, availabilityStatus: 'BOTH',
  galleryThumbnailUrl: '/vag-assets/missing-checkout-fixture.png'
};
const guestCart = [{artworkId: artwork.artworkId, type: 'BUYING'}];
const customer = {username: 'auth-fixture', roles: [{authority: 'ROLE_CUSTOMER'}], token: 'fixture-session'};
const registrations = [];
const browser = await chromium.launch({channel: 'msedge', headless: true});

async function openHome(selection, demo = false, capacity = true) {
  const page = await browser.newPage({locale: 'de-AT', viewport: {width: 390, height: 844}});
  const pageErrors = [];
  page.on('pageerror', error => pageErrors.push(error));
  if (selection.length) {
    await page.addInitScript(items => localStorage.setItem('vag-guest-cart', JSON.stringify(items)), selection);
  }
  await page.route('**' + artwork.galleryThumbnailUrl, route => route.fulfill({status: 404}));
  await page.route('**/api/**', async route => {
    const request = route.request();
    switch (new URL(request.url()).pathname) {
      case '/api/public/access-policy':
        await route.fulfill({json:{registrationAllowed:!demo || capacity, accounts: demo ? ['Admin','Employee','Customer'].map(role=>({role, username:role.toLowerCase(), password:'fixture-public-demo'})) : []}});
        break;
      case '/api/public/register':
        registrations.push(request.postDataJSON());
        await route.fulfill({status: 200});
        break;
      case '/api/public/login':
      case '/api/me':
        await route.fulfill({json: customer});
        break;
      case '/api/public/artworks':
        await route.fulfill({json: [artwork]});
        break;
      default:
        await route.fulfill({json: []});
    }
  });
  await page.goto(new URL('/#/home', app).href);
  return {page, pageErrors};
}

async function expectLogin(page) {
  await page.waitForURL('**/#/login');
  await page.getByRole('heading', {name: 'Willkommen zurück', exact: true}).waitFor();
  const form = page.locator('main form');
  await form.getByRole('button', {name: 'Registrieren', exact: true}).waitFor();
  assert.equal(await form.getByRole('button', {name: 'Registrieren', exact: true}).isEnabled(), true);
  for (const label of ['Anmelden', 'Passwort vergessen?', 'Bestätigungslink anfordern']) {
    assert.equal(await form.getByRole('button', {name: label, exact: true}).isVisible(), true);
  }
}

async function expectHomeImage(page) {
  const image = page.locator('main .home-gallery-image');
  await image.waitFor();
  await image.evaluate(element => element.decode());
  const layout = await image.evaluate(element => {
    const main = element.parentElement;
    const panel = main.querySelector('.home-entry-panel');
    const rect = node => {
      const {top, bottom, left, right, width, height} = node.getBoundingClientRect();
      return {top, bottom, left, right, width, height};
    };
    return {image: rect(element), main: rect(main), panel: rect(panel), heading: rect(panel.querySelector('h1')),
      actions: rect(panel.querySelector('.entry-actions')), header: rect(document.querySelector('header')),
      footer: rect(document.querySelector('footer')), viewportHeight: window.innerHeight,
      viewportWidth: document.documentElement.clientWidth, scrollHeight: document.documentElement.scrollHeight,
      source: element.currentSrc, intrinsicRatio: element.naturalWidth / element.naturalHeight,
      opacity: Number(getComputedStyle(element).opacity), filter: getComputedStyle(element).filter,
      objectFit: getComputedStyle(element).objectFit, background: getComputedStyle(main).backgroundImage,
      panelBackground: getComputedStyle(panel).backgroundColor,
      surroundingFilters: [main, panel, document.querySelector('header'), document.querySelector('footer')]
        .map(node => getComputedStyle(node).filter)};
  });
  assert.ok(Math.abs(layout.intrinsicRatio - 16 / 9) < .02);
  assert.equal(layout.objectFit, 'cover');
  assert.ok(layout.opacity > .7 && layout.opacity < 1);
  assert.match(layout.filter, /sepia\(0\.42\)/);
  assert.deepEqual(layout.surroundingFilters, ['none', 'none', 'none', 'none']);
  assert.match(layout.background, /linear-gradient/);
  assert.match(layout.panelBackground, /rgba\(/);
  for (const edge of ['top', 'bottom', 'left', 'right']) {
    assert.ok(Math.abs(layout.image[edge] - layout.main[edge]) <= 1, `Bildkante ${edge}`);
  }
  assert.ok(Math.abs(layout.main.width - layout.viewportWidth) <= 1);
  assert.ok(Math.abs(layout.header.bottom - layout.main.top) <= 1);
  assert.ok(Math.abs(layout.main.bottom - layout.footer.top) <= 1);
  assert.ok(Math.abs(layout.footer.bottom - layout.viewportHeight) <= 1);
  assert.ok(layout.scrollHeight <= layout.viewportHeight + 1);
  assert.ok(layout.panel.top > layout.image.top && layout.panel.bottom <= layout.image.bottom);
  assert.ok(layout.panel.left >= layout.image.left && layout.panel.right <= layout.image.right);
  for (const content of [layout.heading, layout.actions]) {
    assert.ok(content.top >= layout.panel.top && content.bottom <= layout.panel.bottom);
    assert.ok(content.left >= layout.panel.left && content.right <= layout.panel.right);
  }
  assert.ok(Math.abs((layout.panel.left + layout.panel.right) / 2 - layout.viewportWidth / 2) <= 1);
  assert.match(layout.source, /\/assets\/vag\/home-gallery-globe-(960|1600|2400)\.webp$/);
  assert.equal(await image.getAttribute('alt'), 'Metallglobus mit Kontinenten aus Draht in einer beleuchteten Kunstgalerie');
  return layout.source;
}

async function showRegistration(page) {
  const form = page.locator('main form');
  await form.getByLabel('Benutzername', {exact: true}).fill('previous-sign-in-fixture');
  await form.getByLabel('Passwort', {exact: true}).fill('previous-fixture-password');
  assert.equal(await form.getByLabel('Passwort', {exact: true}).getAttribute('autocomplete'), 'current-password');
  await form.getByRole('button', {name: 'Registrieren', exact: true}).click();
  await page.waitForURL('**/#/register');
  await page.getByRole('heading', {name: 'Registrieren', exact: true}).waitFor();
  assert.equal(page.context().pages().length, 1);
  assert.equal(await form.getAttribute('id'), 'vag-sign-up');
  assert.equal(await form.getByLabel('E-Mail', {exact: true}).getAttribute('name'), 'sign-up-email');
  assert.equal(await form.getByLabel('Passwort', {exact: true}).getAttribute('autocomplete'), 'new-password');
  assert.equal(await form.getByLabel('Passwort wiederholen', {exact: true}).getAttribute('autocomplete'), 'new-password');
  assert.equal(await form.locator('input').evaluateAll(fields => fields.every(field =>
    field.type === 'checkbox' ? !field.checked : field.value === ''
  )), true);
  assert.equal(await form.locator('[aria-invalid="true"]').count(), 0);
}

try {
  const empty = await openHome([]);
  await empty.page.getByRole('link', {name: 'Anmelden/Registrieren', exact: true}).waitFor();
  assert.deepEqual(await empty.page.locator('main .entry-actions a').allTextContents(),
    ['Zur Galerie', 'Künstler entdecken', 'Anmelden/Registrieren']);
  assert.match(await expectHomeImage(empty.page), /home-gallery-globe-960\.webp$/);
  await empty.page.setViewportSize({width: 1440, height: 900});
  await empty.page.waitForFunction(() => document.querySelector('.home-gallery-image')?.currentSrc.includes('home-gallery-globe-1600.webp'));
  await expectHomeImage(empty.page);
  for (const [width, height] of [[1366, 768], [1280, 720], [1024, 600], [1920, 1080]]) {
    await empty.page.setViewportSize({width, height});
    await expectHomeImage(empty.page);
  }
  const largeImage = await empty.page.request.get(new URL('/assets/vag/home-gallery-globe-2400.webp', app).href);
  assert.equal(largeImage.status(), 200);
  assert.match(largeImage.headers()['content-type'], /^image\/webp/);
  await empty.page.setViewportSize({width: 390, height: 844});
  await empty.page.getByRole('link', {name: 'Anmelden/Registrieren', exact: true}).click();
  await expectLogin(empty.page);
  await showRegistration(empty.page);
  await empty.page.getByRole('button', {name: 'Zur Anmeldung', exact: true}).click();
  await expectLogin(empty.page);
  await empty.page.getByRole('navigation', {name: 'Hauptnavigation'}).getByRole('link', {name: 'Home', exact: true}).click();
  await empty.page.getByRole('link', {name: 'Warenkorb', exact: true}).click();
  await expectLogin(empty.page);
  await empty.page.getByRole('navigation', {name: 'Hauptnavigation'}).getByRole('link', {name: 'Home', exact: true}).click();
  await empty.page.getByRole('navigation', {name: 'Hauptnavigation'}).getByRole('link', {name: 'Anmelden', exact: true}).click();
  await expectLogin(empty.page);
  await empty.page.route('**/api/public/login', route => route.fulfill({
    status: 429, headers: {'Retry-After': '2'}
  }));
  const limitedForm = empty.page.locator('#vag-sign-in');
  await limitedForm.getByLabel('Benutzername', {exact: true}).fill(customer.username);
  await limitedForm.getByLabel('Passwort', {exact: true}).fill('fixture-login');
  await limitedForm.getByRole('button', {name: 'Anmelden', exact: true}).click();
  await empty.page.getByText('Zu viele Anmeldeversuche. Bitte warte 2 Sekunden.', {exact: true}).waitFor();
  assert.equal(await limitedForm.getByRole('button', {name: 'Anmelden', exact: true}).isEnabled(), true);
  assert.equal(await empty.page.evaluate(() => sessionStorage.getItem('vag-token')), null);
  assert.deepEqual(empty.pageErrors, []);

  const {page, pageErrors} = await openHome(guestCart);
  await page.getByRole('link', {name: 'Warenkorb (1)', exact: true}).click();
  await expectLogin(page);
  await showRegistration(page);
  assert.deepEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('vag-guest-cart'))), guestCart);

  const form = page.locator('main form');
  const registration = {
    Benutzername: customer.username, 'E-Mail': 'auth-fixture@example.test', Passwort: 'fixture-password',
    'Passwort wiederholen': 'fixture-password', Vorname: 'Test', Nachname: 'Fixture',
    Geburtsdatum: '1990-01-01', Telefon: '+431234567', Straße: 'Testgasse', Hausnummer: '1',
    Postleitzahl: '1010', Ort: 'Wien', Land: 'Österreich'
  };
  const submitRegistration = form.getByRole('button', {name: 'Registrieren', exact: true});
  const validationMessage = form.getByText('Bitte füllen Sie alle Pflichtfelder aus.', {exact: true});
  const field = label => form.getByLabel(label, {exact: true});
  assert.equal(await submitRegistration.isEnabled(), true);
  await submitRegistration.click();
  await validationMessage.waitFor();
  assert.equal(await form.locator('[aria-invalid="true"]').count(), Object.keys(registration).length + 1);
  assert.equal(await validationMessage.evaluate(message => getComputedStyle(message).color), 'rgb(183, 28, 28)');
  assert.equal(await field('E-Mail').evaluate(input => getComputedStyle(input).borderTopColor), 'rgb(198, 40, 40)');
  assert.equal(registrations.length, 0);

  for (const [label, value] of Object.entries(registration)) {
    await field(label).fill(value);
  }
  await form.getByRole('checkbox').check();
  assert.equal(await validationMessage.count(), 0);

  const invalidFields = {'E-Mail': 'keine-mailadresse', Geburtsdatum: '2999-01-01', Telefon: '  ',
    Postleitzahl: '1a', 'Passwort wiederholen': 'abweichendes-kennwort'};
  for (const [label, value] of Object.entries(invalidFields)) await field(label).fill(value);
  await submitRegistration.click();
  await validationMessage.waitFor();
  assert.equal(await form.locator('[aria-invalid="true"]').count(), Object.keys(invalidFields).length);
  assert.equal(await field('Vorname').inputValue(), registration.Vorname);
  assert.equal(registrations.length, 0);
  for (const label of Object.keys(invalidFields)) {
    assert.equal(await field(label).getAttribute('aria-invalid'), 'true');
    await field(label).fill(registration[label]);
    assert.equal(await field(label).getAttribute('aria-invalid'), null);
  }
  assert.equal(await validationMessage.count(), 0);
  await submitRegistration.click();
  await page.getByRole('status').filter({hasText: 'Registrierung gespeichert.'}).waitFor();
  await expectLogin(page);
  assert.equal(registrations.length, 1);
  assert.equal(registrations[0].privacyAcknowledged, true);
  assert.equal(registrations[0].email, registration['E-Mail']);
  assert.deepEqual(await page.evaluate(() => JSON.parse(localStorage.getItem('vag-guest-cart'))), guestCart);

  await form.getByLabel('Benutzername', {exact: true}).fill(customer.username);
  await form.getByLabel('Passwort', {exact: true}).fill(registration.Passwort);
  const missingPreview = page.waitForResponse(response => new URL(response.url()).pathname === artwork.galleryThumbnailUrl);
  await form.getByRole('button', {name: 'Anmelden', exact: true}).click();
  await page.waitForURL('**/#/checkout');
  await page.getByText(artwork.title, {exact: true}).waitFor();
  assert.equal((await missingPreview).status(), 404);
  await page.locator('.checkout-artwork-image[src="/assets/vag/default_artwork.png"]').evaluate(image => image.decode());
  assert.equal(await page.evaluate(() => localStorage.getItem('vag-guest-cart')), null);
  await page.getByRole('navigation', {name: 'Hauptnavigation'}).getByRole('link', {name: 'Home', exact: true}).click();
  await page.getByRole('heading', {name: 'Virtual Art Gallery', exact: true}).waitFor();
  assert.deepEqual(await page.locator('main .entry-actions a').allTextContents(),
    ['Zur Galerie', 'Künstler entdecken']);
  await expectHomeImage(page);
  await page.getByRole('link', {name: 'Warenkorb (1)', exact: true}).click();
  await page.waitForURL('**/#/checkout');
  await page.getByText(artwork.title, {exact: true}).waitFor();
  assert.deepEqual(pageErrors, []);
  const demo = await openHome([], true);
  await demo.page.setViewportSize({width:1440,height:900});
  const access = demo.page.locator('.demo-access');
  await access.waitFor();
  assert.deepEqual(await access.locator('p').allTextContents(), [
    'Employee · employee',
    'Customer · customer'
  ]);
  assert.equal(await access.evaluate(node => getComputedStyle(node).color), 'rgb(119, 114, 122)');
  const placement = await access.evaluate(node => {
    const box=node.getBoundingClientRect(), footer=node.closest('footer').getBoundingClientRect();
    const image=document.querySelector('.home-gallery-image').getBoundingClientRect();
    return box.top>=image.bottom && box.left>footer.width/2 && box.bottom<=footer.bottom;
  });
  assert(placement);
  await demo.page.getByRole('link',{name:'Anmelden/Registrieren',exact:true}).click();
  await demo.page.getByRole('heading',{name:'Willkommen zurück'}).waitFor();
  await demo.page.getByRole('button',{name:'Registrieren',exact:true}).waitFor();
  await demo.page.goto(new URL('/#/register',app).href);
  await demo.page.locator('vag-customer-registration-form').waitFor();
  await demo.page.close();

  const full = await openHome([], true, false);
  await full.page.locator('.demo-access').waitFor();
  await full.page.getByRole('link',{name:'Anmelden/Registrieren',exact:true}).click();
  await full.page.getByRole('heading',{name:'Willkommen zurück'}).waitFor();
  assert.equal(await full.page.getByRole('button',{name:'Registrieren',exact:true}).count(), 0);
  await full.page.goto(new URL('/#/register',app).href);
  await full.page.waitForURL('**/#/login');
  assert.equal(await full.page.locator('vag-customer-registration-form').count(), 0);
  await full.page.close();
  console.log('Edge: responsives Startseitenbild, Gast-Einstiege, leere Registrierung, Feldvalidierung und Gastwarenkorb-Übernahme geprüft.');
} finally {
  await browser.close();
}
