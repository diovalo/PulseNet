// Composes the README hero and the social preview from the real screenshots:
//   node scripts/hero.mjs      (after scripts/capture.mjs; needs `npm ci` in frontend/)
import { readFileSync } from 'node:fs';
import { createRequire } from 'node:module';

const require = createRequire(new URL('../frontend/package.json', import.meta.url));
const { chromium } = require('@playwright/test');
const embed = (path, type) => `data:${type};base64,${readFileSync(path).toString('base64')}`;
const shot = (name) => embed(`docs/screenshots/${name}.png`, 'image/png');
const font = (family, file) =>
  `@font-face{font-family:${family};font-weight:200 900;src:url(${embed(`frontend/node_modules/@fontsource-variable/${file}`, 'font/woff2')})}`;

const page = (height, headline) => `<style>
${font('Display', 'bricolage-grotesque/files/bricolage-grotesque-latin-wght-normal.woff2')}
${font('Text', 'instrument-sans/files/instrument-sans-latin-wght-normal.woff2')}
*{box-sizing:border-box;margin:0}
body{width:1280px;height:${height}px;background:#28349f;overflow:hidden;position:relative;color:#fff;font-family:Text}
.pulse{position:absolute;left:0;top:${headline ? 20 : 30}px;width:1280px;height:250px;opacity:.3}
header{position:absolute;left:64px;top:${headline ? 52 : 44}px;display:flex;align-items:center;gap:20px}
header svg{width:72px;height:72px}
h1{font:700 68px/1 Display;letter-spacing:-.02em}
p{position:absolute;left:64px;top:${headline ? 148 : 136}px;font:500 28px/1.35 Text;color:#d9defe}
img{position:absolute;display:block}
.desk{width:800px;left:64px;top:${headline ? 236 : 222}px;border-radius:12px;box-shadow:0 24px 60px #0b1040a6}
.dark{width:560px;left:672px;top:${headline ? 300 : 300}px;border-radius:12px;box-shadow:0 24px 60px #0b1040b3}
.phone{width:216px;left:1000px;top:${headline ? 90 : 92}px;border-radius:26px;border:7px solid #10163f;box-shadow:0 24px 60px #0b1040cc}
</style>
<svg class="pulse" viewBox="0 0 1280 250" fill="none" stroke="#aab4ff" stroke-width="4" stroke-linejoin="round"><path d="M690 140h40l34-120 52 210 40-150 26 60h60l24-30 22 30h292"/></svg>
<header><svg viewBox="0 0 32 32"><rect width="32" height="32" rx="7" fill="#fff"/><path d="M4 18h5l3.2-9 5.4 15 3.4-10 1.8 4H28" fill="none" stroke="#3d4fe0" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"/></svg><h1>PulseNet</h1></header>
<p>A complete social network in Java and React</p>
<img class="desk" src="${shot('desktop-home')}"><img class="dark" src="${shot('desktop-dark-home')}"><img class="phone" src="${shot('mobile-profile')}">`;

const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH || undefined });
for (const [file, height, social, scale] of [
  ['assets/hero.png', 690, false, 1.5],
  ['assets/social-preview.png', 640, true, 1],
]) {
  const tab = await browser.newPage({ viewport: { width: 1280, height }, deviceScaleFactor: scale });
  await tab.setContent(page(height, social));
  await tab.evaluate(() => document.fonts.ready);
  await tab.screenshot({ path: file });
}
await browser.close();
