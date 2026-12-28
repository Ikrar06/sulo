// The NEOSIA page script for the native app (native/android), out of the same source as the app of 1.2.0.
//
//   node scripts/native-page-script.mjs           write it
//   node scripts/native-page-script.mjs --check   fail when the written one is no longer what the source gives

import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { dirname } from 'node:path';
import { fileURLToPath } from 'node:url';
import { build } from 'vite';

const at = (path) => fileURLToPath(new URL(path, import.meta.url));
const target = at('../../../native/android/src/main/assets/neosia-main.js');

const result = await build({
  configFile: false,
  logLevel: 'warn',
  resolve: { alias: { '@sulo/core': at('../../../packages/core/src') } },
  build: {
    write: false,
    target: 'es2022',
    minify: true,
    lib: { entry: at('../src/neosia/page-script.ts'), formats: ['iife'], name: 'SuloNeosiaPage', fileName: () => 'neosia-main.js' },
  },
});
const code = [result].flat()[0].output[0].code;

if (process.argv.includes('--check')) {
  let written = '';
  try {
    written = readFileSync(target, 'utf8');
  } catch {
    // Reported below.
  }
  if (written !== code) {
    console.error('native-page-script: the native app has an older page script. Run: node apps/mobile/scripts/native-page-script.mjs');
    process.exit(1);
  }
  console.log('native-page-script: up to date.');
} else {
  mkdirSync(dirname(target), { recursive: true });
  writeFileSync(target, code);
  console.log(`native-page-script: ${code.length} characters.`);
}
