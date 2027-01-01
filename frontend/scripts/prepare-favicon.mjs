import {copyFileSync, constants, mkdirSync, readdirSync, existsSync, readFileSync, rmSync, writeFileSync} from 'node:fs';

// Lokale Originalmedien haben Vorrang. Ein frischer Checkout erhält freie Beispielgrafiken.
const samples = new URL('../public/samples/', import.meta.url);
const assets = new URL('../public/assets/vag/', import.meta.url);
mkdirSync(assets, {recursive: true});
for (const name of readdirSync(samples)) {
  const target = new URL(name, assets);
  if (!existsSync(target)) copyFileSync(new URL(name, samples), target, constants.COPYFILE_EXCL);
}

const logo = new URL('../public/assets/vag/VAG_LOGO.png', import.meta.url);
const favicon = new URL('../public/assets/vag/VAG_FAVICON.svg', import.meta.url);

if (existsSync(logo)) {
  const png = readFileSync(logo).toString('base64');
  writeFileSync(favicon, `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
  <defs>
    <clipPath id="round"><circle cx="32" cy="32" r="32"/></clipPath>
  </defs>
  <g clip-path="url(#round)">
    <circle cx="32" cy="32" r="32" fill="white"/>
    <image x="4" y="4" width="56" height="56" href="data:image/png;base64,${png}"/>
  </g>
</svg>
`);
} else {
  rmSync(favicon, {force: true});
}
