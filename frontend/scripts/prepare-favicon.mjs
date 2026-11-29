import {existsSync, readFileSync, rmSync, writeFileSync} from 'node:fs';

const logo = new URL('../public/assets/vag/VAG_LOGO.png', import.meta.url);
const favicon = new URL('../public/assets/vag/VAG_FAVICON.svg', import.meta.url);

if (existsSync(logo)) {
  const png = readFileSync(logo).toString('base64');
  writeFileSync(favicon, `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
  <defs>
    <clipPath id="round"><circle cx="32" cy="32" r="32"/></clipPath>
    <filter id="ink" color-interpolation-filters="sRGB">
      <feColorMatrix type="matrix" values="
        0 0 0 0 0
        0 0 0 0 0
        0 0 0 0 0
        -0.2126 -0.7152 -0.0722 0 1" result="blackInk"/>
      <feComposite in="blackInk" in2="SourceAlpha" operator="in"/>
    </filter>
  </defs>
  <g clip-path="url(#round)">
    <image x="4" y="4" width="56" height="56" filter="url(#ink)"
           href="data:image/png;base64,${png}"/>
  </g>
</svg>
`);
} else {
  rmSync(favicon, {force: true});
}
