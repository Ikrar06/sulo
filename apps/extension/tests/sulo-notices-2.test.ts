import { createHash } from 'node:crypto';
import { describe, expect, it } from 'vitest';
import { SKY_MOODS } from '@sulo/core/dashboard/sky-mood';
import type { Scheduler } from '@sulo/core/net/scheduler';
import { extensionUpdate, parseExtensionRelease } from '@sulo/core/remote/extension-release';
import { refreshThemePictures, skyOf, THEME_FAILED_KEY, type PictureStore } from '@sulo/core/remote/theme-files';
import { THEME_BASE } from '@sulo/core/remote/theme';
import { buildNotices, closeMessage, explains, NO_MEMORY, readNoticeMemory, updateLater, type NoticeInput } from '@sulo/core/view/notices';
import { newsSections, type NewsFacts } from '@sulo/core/view/news-page';
import { messagesFor } from '@sulo/core/i18n';
import { newsWords } from '@sulo/core/i18n/ext2-news';
import { fixedClock, memoryStore } from './helpers';

const NOW = 1_795_000_000;
const DAY = 86_400;
const both = (t: string) => ({ id: t, en: t });
const message = (id: string, level: string, more: object = {}) => ({ id, level, title: both(id), line: both('x'), body: both('y'), start: NOW - 60, end: NOW + DAY, ...more });
const input = (more: Partial<NoticeInput> = {}): NoticeInput => ({ config: {}, memory: NO_MEMORY, ready: null, version: '2.0.0', now: NOW, ...more });
const release = (r: object) => ({ extension: { release: r } });

describe('the oldest version that still reads SIKOLA', () => {
  it('is read whole or not at all', () => {
    expect(parseExtensionRelease({ release: { minVersionCode: 20100 } })).toEqual({ minVersionCode: 20100, requiredFrom: null, readOnlyAllowed: true });
    for (const bad of [undefined, {}, { release: 5 }, { release: { minVersionCode: '20100' } }, { release: { minVersionCode: 20100, requiredFrom: 'besok' } }, { release: { minVersionCode: 20100, readOnlyAllowed: 'ya' } }]) expect(parseExtensionRelease(bad)).toBeNull();
  });
  it('stops an older version, from its day on', () => {
    expect(extensionUpdate(release({ minVersionCode: 20000 }), '2.0.0', NOW)).toEqual({ kind: 'none' });
    expect(extensionUpdate(release({ minVersionCode: 20100 }), '2.0.0', NOW)).toEqual({ kind: 'required', readOnlyAllowed: true });
    expect(extensionUpdate(release({ minVersionCode: 20100, requiredFrom: NOW + 1 }), '2.0.0', NOW)).toEqual({ kind: 'before', day: NOW + 1 });
    expect(extensionUpdate(release({ minVersionCode: 20100, requiredFrom: NOW, readOnlyAllowed: false }), '2.0.0', NOW)).toEqual({ kind: 'required', readOnlyAllowed: false });
  });
});

describe('the one row', () => {
  const broadcasts = [message('info', 'info'), message('down', 'gangguan'), message('important', 'penting')];
  it('tells the most pressing, and a version with a date before all', () => {
    expect(buildNotices(input()).row).toBeNull();
    expect(buildNotices(input({ config: { broadcasts }, ready: '2.1.0' })).row).toMatchObject({ message: { id: 'important' }, closes: false });
    expect(buildNotices(input({ config: { broadcasts, ...release({ minVersionCode: 20100, requiredFrom: NOW + DAY }) } })).row).toEqual({ kind: 'update', version: null, before: NOW + DAY });
    expect(buildNotices(input({ config: { broadcasts, ...release({ minVersionCode: 20100 }) } }))).toMatchObject({ row: null, required: { readOnlyAllowed: true } });
  });
  it('goes to the next when one is closed; an important one cannot be', () => {
    const memory = { ...NO_MEMORY, closed: ['important', 'down'] };
    const told = buildNotices(input({ config: { broadcasts }, memory }));
    expect(told.row).toMatchObject({ message: { id: 'important' } });
    expect(told.closed.map((b) => b.id)).toEqual(['down']);
    expect(buildNotices(input({ config: { broadcasts: broadcasts.slice(0, 2) }, memory })).row).toMatchObject({ message: { id: 'info' }, closes: true });
  });
  it('offers a version that is ready, again after three days', () => {
    const row = { kind: 'update', version: '2.1.0', before: null };
    expect(buildNotices(input({ ready: '2.1.0' })).row).toEqual(row);
    expect(buildNotices(input({ ready: '2.0.0' })).row).toBeNull();
    const later = (at: number, version = '2.1.0') => buildNotices(input({ ready: '2.1.0', memory: { ...NO_MEMORY, later: { version, at } } })).row;
    expect(later(NOW - DAY)).toBeNull();
    expect(later(NOW - 3 * DAY)).toEqual(row);
    expect(later(NOW - DAY, '2.0.9')).toEqual(row);
  });
  it('stands for the line about old data when it says why', () => {
    const row = buildNotices(input({ config: { broadcasts: [message('down', 'gangguan')] } })).row;
    expect(explains(row, 'stale')).toBe(true);
    expect(explains(row, 'session_expired')).toBe(false);
    expect(explains(null, 'stale')).toBe(false);
  });
  it('remembers what was closed, and survives unreadable data', async () => {
    const store = memoryStore({});
    await closeMessage(store, 'a');
    await updateLater(store, '2.1.0', NOW);
    await closeMessage(store, 'b');
    expect(await readNoticeMemory(store)).toEqual({ closed: ['a', 'b'], later: { version: '2.1.0', at: NOW } });
    expect(await readNoticeMemory(memoryStore({ 'global:notices': { closed: 'a', later: 4 } }))).toEqual(NO_MEMORY);
  });
});

describe('a closed message in Kabar', () => {
  it('is there, read, and only while nothing is filtered', () => {
    const facts: NewsFacts = { tasks: [], followed: new Set(), courseNames: {}, now: NOW, timeZone: 'Asia/Makassar', m: messagesFor('id'), w: newsWords('id') };
    const closed = [{ id: 'a', at: NOW - 60, title: 'Judul', line: 'Baris' }];
    expect(newsSections([], { kind: null, courseId: null }, facts, closed).flatMap((s) => s.rows)).toMatchObject([{ id: 'sulo-a', unread: false, to: { message: 'a' } }]);
    expect(newsSections([], { kind: 'grades', courseId: null }, facts, closed)).toEqual([]);
    expect(newsSections([], { kind: null, courseId: '5' }, facts, closed)).toEqual([]);
  });
});

describe('another sky', () => {
  const picture = (seed: string) => {
    const bytes = new TextEncoder().encode(`RIFF0000WEBP${seed}`);
    return { bytes, entry: { size: bytes.length, sha256: createHash('sha256').update(bytes).digest('hex') } };
  };
  const files = { 'lebar-terang': picture('lt'), 'lebar-gelap': picture('lg'), 'hari-terang': picture('ht'), 'hari-gelap': picture('hg') };
  const pictures = Object.fromEntries(Object.entries(files).map(([k, f]) => [k, f.entry]));
  const theme = { id: 'langit-baru', start: '2026-11-10', end: '2026-11-20', pictures };
  const world = (answer: (name: string) => Uint8Array | null, stored: string[] = []) => {
    const kept = new Set(stored);
    const asked: string[] = [];
    const keep: PictureStore = { names: async () => [...kept], put: async (n) => void kept.add(n), remove: async (n) => void kept.delete(n) };
    const scheduler = {
      request: async (domain: string, url: string) => {
        asked.push(url);
        expect(domain).toBe('sulo-data');
        const bytes = answer(url.slice(`${THEME_BASE}langit-baru/`.length, -'.webp'.length));
        return bytes ? { kind: 'response', response: new Response(bytes as BodyInit) } : { kind: 'network_error' };
      },
    } as unknown as Scheduler;
    const store = memoryStore({});
    const run = (raw: unknown, today = '2026-11-12', now = NOW) => refreshThemePictures({ scheduler, store, clock: fixedClock(today, 10, now), pictures: keep, surfaces: ['lebar', 'popup'] }, raw, today);
    return { kept, asked, store, run };
  };
  const right = (name: string) => files[name as keyof typeof files].bytes;

  it('fetches only what this device shows, once', async () => {
    const w = world(right);
    await w.run([theme]);
    await w.run([theme]);
    expect(w.asked).toEqual([`${THEME_BASE}langit-baru/lebar-terang.webp`, `${THEME_BASE}langit-baru/lebar-gelap.webp`]);
    expect(w.kept.size).toBe(2);
    const sky = skyOf([theme], '2026-11-12', 'lebar', w.kept)!;
    expect(SKY_MOODS.map((mood) => sky.pictures[mood] === pictures['lebar-gelap']!.sha256)).toEqual([false, false, false, true, true, true, true]);
    expect(skyOf([theme], '2026-11-12', 'popup', w.kept)).toBeNull();
    expect(skyOf([theme], '2026-11-21', 'lebar', w.kept)).toBeNull();
  });
  it('refuses a picture that is not the one named, and waits a day', async () => {
    const w = world((name) => (name === 'lebar-gelap' ? new TextEncoder().encode('<svg onload="x"/>') : right(name)));
    await w.run([theme]);
    await w.run([theme]);
    expect(w.asked).toHaveLength(2);
    expect(skyOf([theme], '2026-11-12', 'lebar', w.kept)).toBeNull();
    expect(Object.keys((await w.store.get<object>(THEME_FAILED_KEY))!)).toEqual([pictures['lebar-gelap']!.sha256]);
    await w.run([theme], '2026-11-13', NOW + DAY);
    expect(w.asked).toHaveLength(3);
  });
  it('fetches a week ahead, and removes what is over or taken out', async () => {
    const w = world(right, ['lama']);
    await w.run([theme], '2026-11-01');
    expect([w.asked.length, w.kept.size]).toEqual([0, 0]);
    await w.run([theme], '2026-11-03');
    expect(w.kept.size).toBe(2);
    await w.run([theme], '2026-11-21');
    expect(w.kept.size).toBe(0);
    await w.run(undefined);
    expect(w.asked).toHaveLength(2);
  });
});
