// The pictures of another sky, kept in the extension's own cache: the service worker puts them there
// (remote/theme-files.ts) and a page takes them when it opens.

import { skyOf, type PictureStore } from '@sulo/core/remote/theme-files';
import type { ThemeSurface } from '@sulo/core/remote/theme';
import type { SkyMood } from '@sulo/core/dashboard/sky-mood';

const CACHE = 'sulo-sky';
/** Only a name inside the cache; nothing is ever asked from it. */
const KEY = 'https://sky.invalid/';

export const themePictures: PictureStore = {
  names: async () => (await (await caches.open(CACHE)).keys()).map((r) => r.url.slice(KEY.length)),
  put: async (name, bytes) => (await caches.open(CACHE)).put(KEY + name, new Response(bytes, { headers: { 'content-type': 'image/webp' } })),
  remove: async (name) => void (await (await caches.open(CACHE)).delete(KEY + name)),
};
export const clearThemePictures = (): Promise<boolean> => caches.delete(CACHE);

export interface ThemeSky {
  id: string;
  urls: Record<SkyMood, string>;
}

let decided: Promise<ThemeSky | null> | null = null;

async function open(raw: unknown, today: string, surface: ThemeSurface): Promise<ThemeSky | null> {
  const sky = skyOf(raw, today, surface, new Set(await themePictures.names()));
  if (sky === null) return null;
  const cache = await caches.open(CACHE);
  const urls = new Map<string, string>();
  for (const name of new Set(Object.values(sky.pictures))) {
    const found = await cache.match(KEY + name);
    if (!found) return null;
    const url = URL.createObjectURL(await found.blob());
    // Ready to paint before the page is, so the ordinary sky never flashes first.
    await Object.assign(new Image(), { src: url }).decode();
    urls.set(name, url);
  }
  return { id: sky.id, urls: Object.fromEntries(Object.entries(sky.pictures).map(([mood, name]) => [mood, urls.get(name)!])) as Record<SkyMood, string> };
}

/** Decided once, when the page opens; a sky that ends or arrives meanwhile shows from the next opening. */
export const themeSky = (raw: unknown, today: string, surface: ThemeSurface): Promise<ThemeSky | null> => (decided ??= raw === undefined ? Promise.resolve(null) : open(raw, today, surface).catch(() => null));
