import { defineConfig } from 'wxt';
import tailwindcss from '@tailwindcss/vite';
import { fileURLToPath } from 'node:url';
import { dummyCampus, type DummyCampus } from './vite/dummy-campus';
import { stripLocalPaths } from './vite/strip-local-paths';
import { NEOSIA_HOST_PERMISSIONS } from '../../packages/core/src/neosia/allowlist';
import { SIPAKAMASE_HOST_PERMISSION } from '../../packages/core/src/sipakamase/allowlist';

const ICONS = {
  16: 'icon/icon-16.png',
  32: 'icon/icon-32.png',
  48: 'icon/icon-48.png',
  128: 'icon/icon-128.png',
};

// Entry points that exist only in development builds.
const DEV_ONLY_ENTRYPOINTS = new Set(['recorder', 'preview']);

/** Read once, and only for `--mode dummy`. */
let campus: DummyCampus | null = null;
const dummyFor = (mode: string) => (mode === 'dummy' ? (campus ??= dummyCampus(process.env)) : null);

// Permissions are deliberately minimal. Adding one needs an issue and the
// maintainer's explicit approval first.
export default defineConfig({
  modules: ['@wxt-dev/module-react'],
  // Workspace (M8a): shared logic comes from packages/core as source. Build
  // output stays in .output/ at the repository root, zips keep their names.
  alias: { '@sulo/core': fileURLToPath(new URL('../../packages/core/src', import.meta.url)), '@sulo/ui': fileURLToPath(new URL('../../packages/ui/src', import.meta.url)) },
  outDir: '../../.output',
  zip: { name: 'sulo' },
  vite: ({ mode }) => ({
    plugins: [...(dummyFor(mode) ? [dummyFor(mode)!.plugin] : []), tailwindcss(), stripLocalPaths()],
  }),
  hooks: {
    // The dummy build's manifest, with a name that cannot be taken for the real one.
    'build:manifestGenerated': (wxt, manifest) => {
      const dummy = dummyFor(wxt.config.mode);
      if (!dummy) return;
      Object.assign(manifest, JSON.parse(dummy.rewrite(JSON.stringify(manifest))), { name: 'Sulo Uji (server dummy)', short_name: 'Sulo Uji' });
      if (manifest.action) manifest.action.default_title = 'Sulo Uji';
    },
    // Dev-only pages exist only in development builds. The "tester" build
    // (pnpm zip:tester) keeps the dev info panel in the popup (request counts
    // per source) but, like production, leaves the recorder and preview out.
    'entrypoints:resolved': (wxt, entrypoints) => {
      if (wxt.config.mode === 'development') return;
      for (const entrypoint of entrypoints) {
        if (DEV_ONLY_ENTRYPOINTS.has(entrypoint.name)) entrypoint.skipped = true;
      }
    },
  },
  manifest: {
    // Name and description come from public/_locales (en and id); Chrome picks
    // the browser's language and falls back to English. Store title: product
    // name and role only; the campus name stays in the description.
    default_locale: 'en',
    name: '__MSG_extName__',
    short_name: 'Sulo',
    description: '__MSG_extDescription__',
    icons: ICONS,
    action: { default_icon: ICONS, default_title: 'Sulo' },
    permissions: ['storage', 'alarms', 'notifications', 'idle'],
    host_permissions: ['https://sikola-v2.unhas.ac.id/*'],
    // NEOSIA module (M7) and Sipakamase module (1.1.0): each asked for in its
    // consent dialog, removed when the module is turned off (core
    // neosia/module.ts, sipakamase/module.ts). Never at install.
    optional_permissions: ['scripting'],
    optional_host_permissions: [...NEOSIA_HOST_PERMISSIONS, SIPAKAMASE_HOST_PERMISSION],
  },
});
