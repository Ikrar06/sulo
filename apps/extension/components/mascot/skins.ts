// The colours of the flame, one small picture for each shade, made by scripts/build-flame.mjs. Loaded
// once for a page (or a run of the service worker); they come with the extension, so no request leaves it.

import normal from './skins/normal.webp';
import bright from './skins/bright.webp';
import alarm from './skins/alarm.webp';
import dim from './skins/dim.webp';
import blue from './skins/blue.webp';
import { SHADES, type Shade, type Skins } from './flame';

const SOURCES: Record<Shade, string> = { normal, bright, alarm, dim, blue };

let loading: Promise<Skins> | null = null;
let ready: Skins | null = null;

const load = async (src: string) => createImageBitmap(await (await fetch(src)).blob());

export function loadSkins(): Promise<Skins> {
  loading ??= Promise.all(SHADES.map(async (shade) => [shade, await load(SOURCES[shade])] as const)).then(
    (pairs) => (ready = Object.fromEntries(pairs) as Skins),
    (error: unknown) => {
      // The next one asks again.
      loading = null;
      throw error;
    },
  );
  return loading;
}

/** Those already loaded, so a second mascot is there in its first frame. */
export const skinsNow = (): Skins | null => ready;
