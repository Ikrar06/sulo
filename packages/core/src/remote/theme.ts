// Another sky (2.0.0), told by config.json's `themes`: for an occasion, or simply until the next one. The code knows
// no occasion by name: it reads dates and pictures. Only the sky changes, on every page alike; never a colour of a
// button, the layout or the mascot. A theme may also greet on a day without classes, and call its days a day off.
//
// Each one is read by itself; one that is not entirely valid is left out and the ordinary sky stays. A picture is
// used only when its size and SHA-256 match, and only WebP is taken: an SVG can carry a script. Pure.

import { bothLanguages, type BothLanguages } from './broadcast';

/** The only host and folder a picture may come from. A theme's folder is its id. */
export const THEME_BASE = 'https://ikrar06.github.io/sulo-data/tema/';
export const THEME_FILE_MAX = 300_000;
export const THEMES_MAX = 12;
/** Pictures are fetched from this many days before the first day on. */
export const THEME_AHEAD_DAYS = 7;
const TITLE_MAX = 32;
const LINE_MAX = 45;
/** A mistyped year must not hide every class and its reminders. */
const DAY_OFF_LONGEST = 14;

/** Behind a phone's page, a phone's whole screen, a tablet, the dashboard, and the popup. */
export const THEME_SURFACES = ['hari', 'penuh', 'tablet', 'lebar', 'popup'] as const;
/** `terang` and `gelap` come together. `pagi` and `sore` may be added for a sky that follows the hour in light mode. */
export const THEME_LIGHTS = ['terang', 'gelap', 'pagi', 'sore'] as const;
export type ThemeSurface = (typeof THEME_SURFACES)[number];
export type ThemeLight = (typeof THEME_LIGHTS)[number];

export interface ThemePicture {
  surface: ThemeSurface;
  light: ThemeLight;
  size: number;
  /** Lowercase hex, 64 characters. */
  sha256: string;
}

/** In place of the title and line of a day without classes. */
export interface Greeting {
  title: BothLanguages;
  line: BothLanguages;
}

export interface Theme {
  id: string;
  /** Local dates, YYYY-MM-DD, both inclusive. No end: until another one begins. */
  start: string;
  end: string | null;
  /** Empty: the sky stays as it is. */
  pictures: readonly ThemePicture[];
  /** This and `holiday` need a last day. */
  greeting: Greeting | null;
  /** The name of the day off its days are, whatever the calendar says. */
  holiday: string | null;
}

const ID = /^[a-z0-9][a-z0-9-]{0,39}$/;
const SHA256 = /^[0-9a-f]{64}$/;
const isObject = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v);

function isDate(v: unknown): v is string {
  if (typeof v !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(v)) return false;
  const at = new Date(`${v}T00:00:00Z`);
  return !Number.isNaN(at.getTime()) && at.toISOString().slice(0, 10) === v;
}

const daysBetween = (from: string, to: string): number => Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86_400_000);

function parsePictures(raw: unknown): ThemePicture[] | null {
  if (!isObject(raw)) return null;
  const pictures: ThemePicture[] = [];
  for (const [name, file] of Object.entries(raw)) {
    const [surface, light, more] = name.split('-');
    const known = THEME_SURFACES.find((k) => k === surface);
    const lit = THEME_LIGHTS.find((k) => k === light);
    if (!known || !lit || more !== undefined || !isObject(file)) return null;
    const { size, sha256 } = file;
    if (typeof size !== 'number' || !Number.isInteger(size) || size <= 0 || size > THEME_FILE_MAX) return null;
    if (typeof sha256 !== 'string' || !SHA256.test(sha256)) return null;
    pictures.push({ surface: known, light: lit, size, sha256 });
  }
  const has = (surface: ThemeSurface, light: ThemeLight): boolean => pictures.some((p) => p.surface === surface && p.light === light);
  const whole = pictures.every((p) => has(p.surface, 'terang') && has(p.surface, 'gelap'));
  return whole && pictures.length > 0 ? pictures : null;
}

function parseGreeting(raw: unknown): Greeting | null {
  if (!isObject(raw)) return null;
  const title = bothLanguages(raw.title, TITLE_MAX);
  const line = bothLanguages(raw.line, LINE_MAX);
  return title && line && { title, line };
}

function parseOne(raw: unknown): Theme | null {
  if (!isObject(raw) || typeof raw.id !== 'string' || !ID.test(raw.id) || !isDate(raw.start)) return null;
  const end = raw.end === undefined ? null : raw.end;
  if (end !== null && (!isDate(end) || end < raw.start)) return null;
  const pictures = raw.pictures === undefined ? [] : parsePictures(raw.pictures);
  if (pictures === null) return null;
  const greeting = end === null ? null : parseGreeting(raw.greeting);
  const holiday = end === null || daysBetween(raw.start, end) >= DAY_OFF_LONGEST ? null : (bothLanguages({ id: raw.holiday, en: raw.holiday }, LINE_MAX)?.id ?? null);
  return pictures.length > 0 || greeting || holiday ? { id: raw.id, start: raw.start, end, pictures, greeting, holiday } : null;
}

/** The valid ones, in the file's order. Of two with one id the first counts. */
export function parseThemes(raw: unknown): Theme[] {
  if (!Array.isArray(raw)) return [];
  const valid = raw.slice(0, THEMES_MAX).map(parseOne).filter((t): t is Theme => t !== null);
  return valid.filter((t, i) => valid.findIndex((other) => other.id === t.id) === i);
}

const isOver = (t: Theme, today: string): boolean => t.end !== null && today > t.end;

/** Of those that hold on this local date, the one that began last. */
function latest(all: readonly Theme[], today: string): Theme | null {
  const now = all.filter((t) => t.start <= today && !isOver(t, today));
  return now.reduce<Theme | null>((last, t) => (last === null || t.start > last.start ? t : last), null);
}

/** The sky in force. An occasion interrupts a lasting sky, which comes back after it; one without pictures leaves the sky alone. */
export const themeOn = (all: readonly Theme[], today: string): Theme | null => latest(all.filter((t) => t.pictures.length > 0), today);

/** Said whether or not the pictures have arrived. */
export const greetingOn = (all: readonly Theme[], today: string): Greeting | null => latest(all.filter((t) => t.greeting !== null), today)?.greeting ?? null;

/** The days off the themes name, for the calendar (calendar/remote.ts). */
export const freeDays = (all: readonly Theme[]): { id: string; name: string; start: string; end: string }[] =>
  all.flatMap((t) => (t.holiday !== null && t.end !== null ? [{ id: `sulo-${t.id}`, name: t.holiday, start: t.start, end: t.end }] : []));

/** Those whose pictures may be fetched now: in force, or the next days'. */
export function themesToFetch(all: readonly Theme[], today: string): Theme[] {
  const now = themeOn(all, today);
  return all.filter((t) => t === now || (t.pictures.length > 0 && t.start > today && daysBetween(today, t.start) <= THEME_AHEAD_DAYS));
}

/** What this surface needs. All of it must have arrived before any of it is shown. Empty: this theme has no sky for it. */
export const picturesFor = (theme: Theme, surface: ThemeSurface): ThemePicture[] => theme.pictures.filter((p) => p.surface === surface);

export const pictureUrl = (theme: Pick<Theme, 'id'>, p: Pick<ThemePicture, 'surface' | 'light'>): string => `${THEME_BASE}${theme.id}/${p.surface}-${p.light}.webp`;
