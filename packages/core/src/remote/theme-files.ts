// Fetches the pictures of another sky (theme.ts) from Sulo's public data: one after the other, each file once,
// only the sizes this device shows, and only when Sulo is opened. A picture is kept only when it is WebP and
// its size and SHA-256 are the ones the config names; one that is not is tried again after a day.

import type { Scheduler } from '../net/scheduler';
import type { Clock, KeyValueStore, UnixSeconds } from '../types';
import { parseThemes, picturesFor, pictureUrl, themeOn, themesToFetch, type Theme, type ThemePicture, type ThemeSurface } from './theme';
import type { SkyMood } from '../dashboard/sky-mood';

export const THEME_FAILED_KEY = 'global:themeFailed';
const RETRY_SEC = 86_400;

/** Where pictures are kept, by SHA-256. */
export interface PictureStore {
  names(): Promise<string[]>;
  put(name: string, bytes: ArrayBuffer): Promise<void>;
  remove(name: string): Promise<void>;
}

const isWebp = (bytes: Uint8Array): boolean => {
  const at = (from: number, word: string) => [...word].every((c, i) => bytes[from + i] === c.charCodeAt(0));
  return bytes.length > 12 && at(0, 'RIFF') && at(8, 'WEBP');
};

export async function pictureIsRight(bytes: ArrayBuffer, picture: Pick<ThemePicture, 'size' | 'sha256'>): Promise<boolean> {
  if (bytes.byteLength !== picture.size || !isWebp(new Uint8Array(bytes))) return false;
  const digest = new Uint8Array(await crypto.subtle.digest('SHA-256', bytes));
  return [...digest].map((b) => b.toString(16).padStart(2, '0')).join('') === picture.sha256;
}

export interface ThemeFetchDeps {
  scheduler: Scheduler;
  store: KeyValueStore;
  clock: Clock;
  pictures: PictureStore;
  surfaces: readonly ThemeSurface[];
}

/** `today`: the local date. Pictures no theme names any more, or whose last day is over, are removed. */
export async function refreshThemePictures(deps: ThemeFetchDeps, raw: unknown, today: string): Promise<void> {
  const themes = parseThemes(raw);
  const mine = (t: Theme) => deps.surfaces.flatMap((s) => picturesFor(t, s));
  const kept = new Set(themes.filter((t) => t.end === null || t.end >= today).flatMap((t) => mine(t).map((p) => p.sha256)));
  const have = new Set(await deps.pictures.names());
  for (const name of have) if (!kept.has(name)) await deps.pictures.remove(name);

  const now = deps.clock.now();
  const stored = (await deps.store.get<Record<string, UnixSeconds>>(THEME_FAILED_KEY)) ?? {};
  const failed = new Map(Object.entries(stored).filter(([name, at]) => kept.has(name) && now - at < RETRY_SEC));
  for (const theme of themesToFetch(themes, today)) {
    for (const picture of mine(theme)) {
      if (have.has(picture.sha256) || failed.has(picture.sha256)) continue;
      const result = await deps.scheduler.request('sulo-data', pictureUrl(theme, picture), { method: 'GET' }, { trigger: 'theme' });
      const bytes = result.kind === 'response' && result.response.ok ? await result.response.arrayBuffer().catch(() => null) : null;
      if (bytes !== null && (await pictureIsRight(bytes, picture))) {
        await deps.pictures.put(picture.sha256, bytes);
        have.add(picture.sha256);
      } else failed.set(picture.sha256, now);
    }
  }
  if (failed.size > 0 || Object.keys(stored).length > 0) await deps.store.set(THEME_FAILED_KEY, Object.fromEntries(failed));
}

const LIGHT: Record<SkyMood, ThemePicture['light']> = { morning: 'pagi', noon: 'terang', afternoon: 'sore', night: 'gelap', 'morning-dark': 'gelap', 'noon-dark': 'gelap', 'afternoon-dark': 'gelap' };

/** The picture (SHA-256) for every mood, or null for the ordinary sky: no theme today, none for this surface, or not all of it is here. */
export function skyOf(raw: unknown, today: string, surface: ThemeSurface, have: ReadonlySet<string>): { id: string; pictures: Record<SkyMood, string> } | null {
  const theme = themeOn(parseThemes(raw), today);
  const own = theme ? picturesFor(theme, surface) : [];
  if (theme === null || own.length === 0 || !own.every((p) => have.has(p.sha256))) return null;
  const named = (light: ThemePicture['light']) => own.find((p) => p.light === light)?.sha256;
  const pictures = Object.fromEntries(Object.entries(LIGHT).map(([mood, light]) => [mood, named(light) ?? named('terang')!])) as Record<SkyMood, string>;
  return { id: theme.id, pictures };
}
