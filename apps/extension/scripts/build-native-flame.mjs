#!/usr/bin/env node
// Makes the still pictures of the three-crest flame for the phone apps, from the same drawings as
// build-flame.mjs: the app icon, the one for themed icons, the tile of "Tentang Sulo", the opening, and
// the mascot where it is only a small picture. The moving one is drawn by the app itself.
// Usage: node scripts/build-native-flame.mjs

import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { chromium } from 'playwright';

const root = new URL('..', import.meta.url).pathname;
const android = join(root, '../../native/android/src/main/res');
const apple = join(root, '../../native/ios/SuloCoba/Assets.xcassets');
const browser = await chromium.launch({ channel: 'chromium' }).catch(() => chromium.launch({ channel: 'chrome' }));
const page = await browser.newPage();
const errors = [];
page.on('pageerror', (e) => errors.push(e.message));
await page.setContent('<!doctype html><title>flame</title>');
for (const file of ['flame.js', 'icon.js']) await page.addScriptTag({ path: join(root, 'scripts/mascot', file) });

/** The colours of the moving one, drawn by build-flame.mjs. */
const SKINS = ['normal', 'bright', 'alarm', 'dim', 'blue'];
const skins = SKINS.map((name) => [name, `data:image/webp;base64,${readFileSync(join(root, 'components/mascot/skins', `${name}.webp`)).toString('base64')}`]);

const files = await page.evaluate(async (skins) => {
  /* global VIEWS, REST, mascot, icon */
  const out = {};
  const canvas = (width, height = width) => Object.assign(document.createElement('canvas'), { width, height });
  const webp = (c, quality = 0.95) => c.toDataURL('image/webp', quality);
  VIEWS.depan.plain = true;
  VIEWS.ikonAndroid.plain = true;

  /** Drawn large and halved until it fits, which keeps the eyes crisp. */
  const tile = (size, options) => {
    let from = canvas(1024);
    icon(from.getContext('2d'), 1024, options);
    while (from.width > size) {
      const next = canvas(Math.max(size, Math.ceil(from.width / 2)));
      const g = next.getContext('2d');
      g.imageSmoothingQuality = 'high';
      g.drawImage(from, 0, 0, next.width, next.width);
      from = next;
    }
    return from;
  };
  /** 72 of the 108 dp are seen; around them the colours just inside go on, for launchers that shift the picture. */
  const bled = (options) => {
    const [side, whole] = [288, 432];
    const edge = (whole - side) / 2;
    const from = tile(side, { corner: 0, android: true, ...options });
    const c = canvas(whole);
    const g = c.getContext('2d');
    const inside = 6;
    const spans = [[inside, 1, 0, edge], [0, side, edge, side], [side - 1 - inside, 1, edge + side, edge]];
    for (const [sx, sw, dx, dw] of spans) for (const [sy, sh, dy, dh] of spans) g.drawImage(from, sx, sy, sw, sh, dx, dy, dw, dh);
    return c;
  };
  out['drawable-xxxhdpi/icon_flame.webp'] = webp(bled({}));
  out['drawable-xxxhdpi/icon_themed.webp'] = webp(bled({ mono: '#000000' }));

  // 38 of 46 dp, as its shadowless room in a row of icons.
  const small = canvas(184);
  small.getContext('2d').drawImage(tile(152, {}), 16, 16);
  out['drawable-xxxhdpi/app_tile.webp'] = webp(small);

  /** With `unit` pixels to a drawn pixel, its foot at x, y. */
  const stand = (c, unit, x, y, pose) => {
    const g = c.getContext('2d');
    const k = (unit * 184.32) / 755;
    g.setTransform(k, 0, 0, k, x - 500 * k, y - 845 * k);
    mascot(g, { ...REST, ...pose });
    return c;
  };
  // The box of 212 by 216 it has on every page.
  out['drawable-nodpi/mascot.webp'] = webp(stand(canvas(424, 432), 2, 212, 2 * 205.9, {}));
  // Exactly the first moment of OpeningFilm: the phone shows this, and the opening goes on from it. 288 dp, 3 pixels each.
  const start = 0.62;
  out['drawable-nodpi/opening_icon.webp'] = webp(stand(canvas(864), 3 * start, 432, 432 + 3 * start * (205.9 - 108), { round: 0.8 }));

  // The iPhone's catalogue takes no webp.
  const png = (name, c) => { out[`${name}.imageset/${name}.png`] = c.toDataURL('image/png'); };
  png('mascot', stand(canvas(424, 432), 2, 212, 2 * 205.9, {}));
  const tileOfThree = canvas(138);
  tileOfThree.getContext('2d').drawImage(tile(114, {}), 12, 12);
  png('app-tile', tileOfThree);
  for (const [name, src] of skins) {
    const image = new Image();
    image.src = src;
    await image.decode();
    const c = canvas(image.width, image.height);
    c.getContext('2d').drawImage(image, 0, 0);
    png(`flame-${name}`, c);
  }
  return out;
}, skins);
await browser.close();
if (errors.length > 0) throw new Error(errors.join('\n'));

for (const [file, data] of Object.entries(files)) {
  const bytes = Buffer.from(data.split(',')[1], 'base64');
  const target = join(file.endsWith('.png') ? apple : android, file);
  mkdirSync(dirname(target), { recursive: true });
  writeFileSync(target, bytes);
  console.log(file, `${(bytes.length / 1024).toFixed(1)} KB`);
}
