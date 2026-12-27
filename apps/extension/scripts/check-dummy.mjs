#!/usr/bin/env node
// Fails when the dummy build still holds an address of the campus systems, or may open one.
// Usage: node scripts/check-dummy.mjs ../../.output/chrome-mv3-dummy

import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

const root = process.argv[2];
if (!root) {
  console.error('check-dummy: give the build folder');
  process.exit(2);
}
const files = readdirSync(root, { recursive: true }).filter((name) => /\.(?:js|html|json|css)$/.test(name));
const REAL = /(?:sikola-v2|neosia|sipakamase)\.unhas\.ac\.id/;
const held = files.filter((name) => REAL.test(readFileSync(join(root, name), 'utf8')));
const manifest = JSON.parse(readFileSync(join(root, 'manifest.json'), 'utf8'));
const opens = [...manifest.host_permissions, ...manifest.optional_host_permissions, ...manifest.content_scripts.flatMap((s) => s.matches)];
const outside = opens.filter((match) => !match.startsWith('http://'));
if (held.length > 0 || outside.length > 0) {
  console.error(`check-dummy: the real campus is still in this build:\n${[...held, ...outside].join('\n')}`);
  process.exit(1);
}
console.log(`Hanya server dummy: ${files.length} berkas diperiksa.`);
