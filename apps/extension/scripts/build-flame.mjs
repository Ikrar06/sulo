#!/usr/bin/env node
// Makes the pictures of the three-crest flame, drawn by Chromium from scripts/mascot/ (no image library):
// - components/mascot/skins/*.webp   the flame's colours, one for each shade
// - components/kit/logo.webp         the app icon beside the word SULO
// - public/icon/icon-{16,32,48,128}.png
// The 128 px icon has 16 px of clear space around it, as the Chrome Web Store asks.
// Usage: node scripts/build-flame.mjs

import { mkdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { chromium } from 'playwright';

const root = new URL('..', import.meta.url).pathname;
// Either will do: nothing here depends on the version.
const browser = await chromium.launch({ channel: 'chromium' }).catch(() => chromium.launch({ channel: 'chrome' }));
const page = await browser.newPage();
const errors = [];
page.on('pageerror', (e) => errors.push(e.message));
await page.setContent('<!doctype html><title>flame</title>');
for (const file of ['flame.js', 'icon.js']) await page.addScriptTag({ path: join(root, 'scripts/mascot', file) });

const files = await page.evaluate(() => {
  /* global VIEWS, skin, icon */
  const out = {};
  const canvas = (size) => Object.assign(document.createElement('canvas'), { width: size, height: size });
  // Without the grain: it is bent and scaled anyway, and noise makes the files several times larger.
  VIEWS.depan.plain = true;
  for (const shade of ['normal', 'bright', 'alarm', 'dim', 'blue']) out[`components/mascot/skins/${shade}.webp`] = skin('depan', shade).toDataURL('image/webp', 0.96);
  /** Drawn large and halved until it fits, which keeps the eyes crisp. */
  const tile = (size, corner) => {
    let from = canvas(1024);
    icon(from.getContext('2d'), 1024, { corner });
    while (from.width > size) {
      const next = canvas(Math.max(size, Math.ceil(from.width / 2)));
      const g = next.getContext('2d');
      g.imageSmoothingQuality = 'high';
      g.drawImage(from, 0, 0, next.width, next.width);
      from = next;
    }
    return from;
  };
  out['components/kit/logo.webp'] = tile(192).toDataURL('image/webp', 0.94);
  for (const size of [16, 32, 48]) out[`public/icon/icon-${size}.png`] = tile(size).toDataURL();
  const store = canvas(128);
  store.getContext('2d').drawImage(tile(96), 16, 16);
  out['public/icon/icon-128.png'] = store.toDataURL();
  return out;
});
await browser.close();
if (errors.length > 0) throw new Error(errors.join('\n'));

mkdirSync(join(root, 'components/mascot/skins'), { recursive: true });
for (const [file, data] of Object.entries(files)) {
  const bytes = Buffer.from(data.split(',')[1], 'base64');
  writeFileSync(join(root, file), bytes);
  console.log(file, `${(bytes.length / 1024).toFixed(1)} KB`);
}
