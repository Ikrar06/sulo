// The data of 2.0.0's broadcasts, skies and percentages: config.json keys `broadcasts`, `themes`, `rollout`.

import { describe, expect, it } from 'vitest';
import { broadcastsFor, canClose, parseBroadcasts } from '@sulo/core/remote/broadcast';
import { remoteConfigSchema } from '@sulo/core/remote/remote-config';
import { drawRolloutNumber, reached, readRolloutNumber } from '@sulo/core/remote/rollout';
import { freeDays, greetingOn, parseThemes, pictureUrl, picturesFor, themeOn, themesToFetch } from '@sulo/core/remote/theme';

const both = (id: string, en = id) => ({ id, en });
const NOW = 1_794_792_000;
const message = (over: object = {}) => ({
  id: 'sikola-mati',
  level: 'gangguan',
  title: both('SIKOLA sedang bermasalah', 'SIKOLA is having trouble'),
  line: both('Banyak yang tidak bisa masuk', 'Many cannot sign in'),
  body: both('Tugas yang sudah ada di Sulo tetap bisa dilihat.', 'What Sulo already has can still be read.'),
  start: NOW - 60,
  end: NOW + 3600,
  ...over,
});
const reader = { app: 'android', version: 20000, now: NOW } as const;

describe('broadcasts', () => {
  it('reads a whole one and fills in what may be missing', () => {
    expect(parseBroadcasts([message()])).toEqual([
      { ...message(), apps: ['android', 'ios', 'extension'], minVersion: 0, maxVersion: 2_100_000_000, action: 'none' },
    ]);
  });

  it.each([
    ['no end', { end: undefined }],
    ['an end before the start', { end: NOW - 61 }],
    ['an end far away', { end: NOW + 90 * 86_400 }],
    ['an unknown level', { level: 'darurat' }],
    ['an unknown action', { action: 'open-page' }],
    ['a link in the words', { body: both('Buka https://example.com') }],
    ['one language', { title: { id: 'Halo' } }],
    ['too long a line', { line: both('a'.repeat(46)) }],
    ['an unknown app', { apps: ['android', 'windows'] }],
    ['no app', { apps: [] }],
    ['versions turned around', { minVersion: 20100, maxVersion: 20000 }],
    ['an odd id', { id: '../x' }],
  ])('leaves out one with %s and keeps the other', (_, over) => {
    expect(parseBroadcasts([message(over), message({ id: 'lain' })]).map((b) => b.id)).toEqual(['lain']);
  });

  it('is nothing when it is no list', () => {
    expect([undefined, null, {}, 'x'].map(parseBroadcasts)).toEqual([[], [], [], []]);
  });

  it('counts the first of two with one id', () => {
    expect(parseBroadcasts([message(), message({ level: 'info' })]).map((b) => b.level)).toEqual(['gangguan']);
  });

  it('puts the most pressing first, then the newest', () => {
    const all = parseBroadcasts([
      message({ id: 'a', level: 'info' }), message({ id: 'b' }), message({ id: 'c', start: NOW - 5 }), message({ id: 'd', level: 'penting' }),
    ]);
    expect(broadcastsFor(all, reader).map((b) => b.id)).toEqual(['d', 'c', 'b', 'a']);
  });

  it('reaches only the app, version and time it is meant for', () => {
    const all = parseBroadcasts([
      message({ id: 'ios', apps: ['ios'] }), message({ id: 'old', maxVersion: 19999 }), message({ id: 'later', start: NOW + 1 }), message({ id: 'over', end: NOW }),
      message({ id: 'mine', apps: ['android'], minVersion: 20000, maxVersion: 20000 }),
    ]);
    expect(broadcastsFor(all, reader).map((b) => b.id)).toEqual(['mine']);
  });

  it('lets everything but an important one be closed', () => {
    expect((['info', 'gangguan', 'penting'] as const).map((level) => canClose({ level }))).toEqual([true, true, false]);
  });
});

const picture = { size: 20_000, sha256: 'a'.repeat(64) };
const pair = (sky: string) => ({ [`${sky}-terang`]: picture, [`${sky}-gelap`]: picture });
const theme = (over: object = {}) => ({ id: 'wisuda-2027', start: '2027-02-08', end: '2027-03-09', pictures: { ...pair('hari'), ...pair('lebar') }, ...over });

describe('themes', () => {
  it('reads one with a name nobody has heard of, with or without an end', () => {
    expect(parseThemes([theme(), theme({ id: 'langit-baru', end: undefined })]).map((t) => [t.id, t.end])).toEqual([['wisuda-2027', '2027-03-09'], ['langit-baru', null]]);
  });

  it.each([
    ['a date that does not exist', { start: '2027-02-30' }],
    ['an end before the start', { end: '2027-02-07' }],
    ['no picture', { pictures: {} }],
    ['a night without its day', { pictures: { 'hari-gelap': picture } }],
    ['only a morning', { pictures: { 'hari-pagi': picture } }],
    ['an unknown file', { pictures: { ...pair('hari'), 'logo.svg': picture } }],
    ['a longer name', { pictures: { ...pair('hari'), 'hari-pagi-x': picture } }],
    ['too large a picture', { pictures: { ...pair('hari'), 'hari-sore': { ...picture, size: 300_001 } } }],
    ['a broken hash', { pictures: { ...pair('hari'), 'hari-sore': { ...picture, sha256: 'abc' } } }],
    ['a folder that climbs', { id: '..' }],
  ])('leaves out one with %s and keeps the other', (_, over) => {
    expect(parseThemes([theme(over), theme({ id: 'lain' })]).map((t) => t.id)).toEqual(['lain']);
  });

  it('is in force on its first and last day, and the one that began last wins', () => {
    const all = parseThemes([theme(), theme({ id: 'pendek', start: '2027-03-01', end: '2027-03-02' })]);
    expect(['2027-02-07', '2027-02-08', '2027-03-01', '2027-03-03', '2027-03-09', '2027-03-10'].map((d) => themeOn(all, d)?.id ?? null)).toEqual([
      null, 'wisuda-2027', 'pendek', 'wisuda-2027', 'wisuda-2027', null,
    ]);
  });

  it('lets an occasion interrupt a lasting sky, which comes back afterwards', () => {
    const all = parseThemes([theme({ id: 'baru', start: '2027-01-01', end: undefined }), theme()]);
    expect(['2027-02-07', '2027-02-08', '2027-03-10', '2030-01-01'].map((d) => themeOn(all, d)?.id)).toEqual(['baru', 'wisuda-2027', 'baru', 'baru']);
  });

  it('may be fetched from a week before, and an outdone one never', () => {
    const all = parseThemes([theme({ id: 'lama', start: '2026-01-01', end: undefined }), theme()]);
    expect(['2027-01-31', '2027-02-01', '2027-03-09', '2027-03-10'].map((d) => themesToFetch(all, d).map((t) => t.id))).toEqual([['lama'], ['lama', 'wisuda-2027'], ['wisuda-2027'], ['lama']]);
  });

  it('names what a surface needs, from the one allowed folder', () => {
    const [one] = parseThemes([theme({ pictures: { ...pair('hari'), 'hari-pagi': picture, ...pair('lebar') } })]);
    if (!one) throw new Error('not read');
    expect(picturesFor(one, 'hari').map((p) => pictureUrl(one, p))).toEqual(['hari-terang', 'hari-gelap', 'hari-pagi'].map((n) => `https://ikrar06.github.io/sulo-data/tema/wisuda-2027/${n}.webp`));
    expect(picturesFor(one, 'popup')).toEqual([]);
  });
});

describe('rollout', () => {
  it('reaches the part it names, and everyone when it names nothing', () => {
    expect([0, 9, 10, 99].map((n) => reached({ 'write.submit': 10 }, 'write.submit', n))).toEqual([true, true, false, false]);
    expect([reached(undefined, 'x', 99), reached({}, 'x', 99), reached({ x: 100 }, 'x', 99), reached({ x: 0 }, 'x', 0)]).toEqual([true, true, true, false]);
  });

  it('never takes a mistake for permission', () => {
    for (const odd of ['50', true, null, 10.5, -1, 101]) expect(reached({ x: odd }, 'x', 0)).toBe(false);
    for (const odd of [null, [], 'x', 5]) expect(reached(odd, 'x', 0)).toBe(false);
  });

  it('draws a number from 0 to 99 and reads only such a one back', () => {
    expect([drawRolloutNumber(() => 0), drawRolloutNumber(() => 0.999999)]).toEqual([0, 99]);
    expect([0, 99, 100, -1, 1.5, '5', null].map(readRolloutNumber)).toEqual([0, 99, null, null, null, null, null]);
  });
});

it('keeps the rest of the config when one of the three is broken', () => {
  const read = remoteConfigSchema.safeParse({ enabled: true, minIntervalMinutes: 60, broadcasts: 'x', themes: 5, rollout: [] });
  expect(read.success).toBe(true);
});

const words = (id: string, en = id) => ({ id, en });
const greeting = { title: words('Selamat Idulfitri', 'Happy Eid'), line: words('Mohon maaf lahir dan batin', 'Wishing you a joyful day') };
const occasion = (over: object = {}) => ({ id: 'idulfitri', start: '2027-03-10', end: '2027-03-11', greeting, holiday: 'Hari Raya Idulfitri', ...over });

describe('a greeting and a day off in a theme', () => {
  it('needs no pictures, and leaves the sky of another one alone', () => {
    const all = parseThemes([theme({ end: undefined }), occasion()]);
    expect(themeOn(all, '2027-03-10')?.id).toBe('wisuda-2027');
    expect(['2027-03-09', '2027-03-10', '2027-03-11', '2027-03-12'].map((d) => greetingOn(all, d)?.title.id ?? null)).toEqual([null, 'Selamat Idulfitri', 'Selamat Idulfitri', null]);
    expect(freeDays(all)).toEqual([{ id: 'sulo-idulfitri', name: 'Hari Raya Idulfitri', start: '2027-03-10', end: '2027-03-11' }]);
    expect(themesToFetch(all, '2027-03-10').map((t) => t.id)).toEqual(['wisuda-2027']);
  });

  it('drops only the part that is wrong', () => {
    const long = { ...greeting, title: words('a'.repeat(33)) };
    const linked = { ...greeting, line: words('Lihat www.contoh.id') };
    for (const wrong of [long, linked, { title: greeting.title }, { ...greeting, line: { id: 'Hanya satu bahasa' } }, 'Halo', null]) {
      const [one] = parseThemes([theme({ greeting: wrong })]);
      expect([one?.id, one?.greeting]).toEqual(['wisuda-2027', null]);
    }
    for (const wrong of ['', ' ', 'a'.repeat(46), 'https://contoh.id', 5]) expect(freeDays(parseThemes([occasion({ holiday: wrong })]))).toEqual([]);
    // Nothing usable is left.
    expect(parseThemes([occasion({ greeting: 'x', holiday: 5 }), { id: 'kosong', start: '2027-03-10' }])).toEqual([]);
  });

  it('never lasts: without a last day neither counts, and a day off ends within two weeks', () => {
    const open = parseThemes([theme({ end: undefined, greeting, holiday: 'Libur' })]);
    expect([greetingOn(open, '2027-02-08'), freeDays(open)]).toEqual([null, []]);
    expect(freeDays(parseThemes([occasion({ end: '2027-03-23' })]))).toHaveLength(1);
    expect(freeDays(parseThemes([occasion({ end: '2027-03-24' })]))).toEqual([]);
  });
});
