import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { CALENDAR_NOTIFY_KINDS, DEFAULT_CALENDAR_NOTIFY } from '@sulo/core/calendar/notify-settings';
import { parseRoute } from '@sulo/core/dashboard/routes';
import { FAQ } from '@sulo/core/help/content';
import { findHelp, helpId, helpWords, TOP_QUESTIONS } from '@sulo/core/i18n/ext2-help';
import { youWords } from '@sulo/core/i18n/ext2-you';
import { accountRows, CALENDAR_GROUPS, calendarGroup, goodMomentToAsk, hoursWith, intakeYears, minuteClock, problemReport, setCalendarGroup, youPlace, type AccountFacts } from '@sulo/core/view/you-page';

const place = (hash: string) => youPlace(parseRoute(hash));
const NOW = Date.UTC(2026, 10, 16, 4) / 1000;
const TZ = 'Asia/Makassar';

describe('where a link lands', () => {
  it('knows every section of 1.2.0', () => {
    expect(place('#pengaturan')).toEqual({ view: 'akun', window: null, part: null });
    expect(place('#pengaturan/pengingat').view).toBe('pengingat');
    expect(place('#pengaturan/notifikasi')).toMatchObject({ view: 'pengingat', part: 'set-notifikasi' });
    expect(place('#pengaturan/kalender').view).toBe('kalender');
    expect(place('#pengaturan/sikola').view).toBe('kirim');
    expect(place('#pengaturan/hapus')).toMatchObject({ view: 'privasi', part: 'set-hapus' });
    expect(place('#pengaturan/neosia')).toMatchObject({ view: 'akun', window: 'neosia' });
    expect(place('#pengaturan/laporan')).toMatchObject({ view: 'akun', window: 'laporan' });
    expect(place('#bantuan/password').view).toBe('bantuan');
    expect(place('#tentang').view).toBe('tentang');
  });
  it('opens the accounts for a name it does not know', () => {
    for (const odd of ['apa-saja', 'constructor', '__proto__']) expect(place(`#pengaturan/${odd}`)).toEqual({ view: 'akun', window: null, part: null });
  });
});

describe('accounts', () => {
  const base: AccountFacts = {
    sikola: { connected: true, expired: false, other: false },
    neosia: { on: true, readAt: NOW, notice: null },
    sipakamase: { on: true, state: 'live', readAt: NOW, notice: null },
  };
  const row = (change: Partial<AccountFacts>, i: number) => accountRows({ ...base, ...change })[i]!;
  it('says SIKOLA is connected, ended, not there, or another one', () => {
    expect(row({}, 0)).toMatchObject({ line: 'sikola', pill: true, act: 'none', manage: true });
    expect(row({ sikola: { connected: true, expired: true, other: false } }, 0)).toMatchObject({ line: 'ended', act: 'signIn', pill: false, manage: true });
    expect(row({ sikola: { connected: false, expired: true, other: false } }, 0)).toMatchObject({ line: 'off', act: 'connect', manage: false });
    expect(row({ sikola: { connected: false, expired: false, other: true } }, 0)).toMatchObject({ line: 'other', act: 'choose', manage: false });
  });
  it('tells a refused permission from one that was never asked', () => {
    const neosia = (notice: 'denied' | 'failed' | null) => row({ neosia: { on: false, readAt: null, notice } }, 1);
    expect(neosia(null)).toMatchObject({ line: 'off', act: 'connect' });
    expect(neosia('denied')).toMatchObject({ line: 'denied', act: 'retry' });
    expect(row({ neosia: { on: true, readAt: null, notice: null } }, 1)).toMatchObject({ line: 'empty', act: 'open', pill: false, manage: true });
    expect(row({}, 1)).toMatchObject({ line: 'neosia', readAt: NOW, act: 'refresh', pill: true });
  });
  it('follows the state of SIPAKAMASE', () => {
    const at = (state: AccountFacts['sipakamase']['state'], readAt: number | null = NOW) => row({ sipakamase: { on: true, state, readAt, notice: null } }, 2);
    expect(at('needs_login', null)).toMatchObject({ line: 'first', act: 'open' });
    expect(at('needs_login')).toMatchObject({ line: 'ended', act: 'signIn' });
    for (const s of ['live', 'resting', 'paused_idle'] as const) expect(at(s)).toMatchObject({ line: 'sipakamase', act: 'refresh', pill: true });
    expect(at('paused_remote')).toMatchObject({ line: 'stopped', act: 'none', manage: true });
    expect(at('broken')).toMatchObject({ line: 'changed', act: 'none', manage: true });
  });
});

describe('fields', () => {
  it('offers the new intake from August, and keeps an older year that was chosen', () => {
    expect(intakeYears(NOW, TZ, null)[0]).toBe(2026);
    expect(intakeYears(Date.UTC(2026, 5, 1) / 1000, TZ, null)[0]).toBe(2025);
    expect(intakeYears(NOW, TZ, 2009).at(-1)).toBe(2009);
    expect(intakeYears(NOW, TZ, 2024)).toHaveLength(12);
  });
  it('writes hours in the language, and keeps one that is not full', () => {
    expect(minuteClock(22 * 60, 'id')).toBe('22.00');
    expect(minuteClock(450, 'en')).toBe('07:30');
    expect(hoursWith(450)).toHaveLength(25);
    expect(hoursWith(420)).toHaveLength(24);
  });
});

describe('calendar reminders', () => {
  it('has every kind in one group', () => {
    expect(Object.values(CALENDAR_GROUPS).flat().sort()).toEqual([...CALENDAR_NOTIFY_KINDS].sort());
  });
  it('names what is on when only part of a group is', () => {
    expect(calendarGroup(DEFAULT_CALENDAR_NOTIFY, 'krs')).toEqual({ on: true, only: null });
    const part = { ...DEFAULT_CALENDAR_NOTIFY, pembatalan: false };
    expect(calendarGroup(part, 'limits')).toEqual({ on: true, only: ['pengunduran', 'sanggah'] });
    const w = youWords('id').calendar;
    expect(w.only(['mundur', 'sanggah nilai'])).toBe('Hanya mundur dan sanggah nilai');
    const off = setCalendarGroup(part, 'limits', false);
    expect(calendarGroup(off, 'limits')).toEqual({ on: false, only: null });
    expect(off.krs).toBe(true);
  });
});

describe('a problem report', () => {
  const report = (log: { at: number; fn: string; status: string }[]) =>
    problemReport({ version: '2.0.0', userAgent: 'Mozilla/5.0 Chrome/143.0 Safari/537.36', lastSyncAt: NOW, lastAttemptAt: NOW, lastOutcome: null, log, neosia: { enabled: true, lastSeenAt: NOW }, notifications: [], ago: '5 menit lalu', accounts: ['sikola', 'neosia'] }, youWords('id').reportWindow).split('\n');
  it('starts with four lines anyone can read', () => {
    expect(report([]).slice(0, 5)).toEqual(['Sulo 2.0.0, Chrome 143', 'Diperbarui 5 menit lalu', 'SIKOLA dan NEOSIA terhubung', 'Tidak ada masalah tercatat', '']);
  });
  it('counts what failed, not what Sulo held back itself', () => {
    const log = ['ok', 'refused:BACKING_OFF', 'http_error 500', 'offline'].map((status) => ({ at: NOW, fn: 'page', status }));
    expect(report(log)[3]).toBe('2 masalah tercatat');
    expect(report(log).join('\n')).toContain('http_error 500 page');
  });
  it('lists accounts as a sentence would', () => {
    const list = youWords('id').reportWindow.connected;
    expect(list([])).toBe('Belum ada akun terhubung');
    expect(list(['SIKOLA', 'NEOSIA', 'SIPAKAMASE'])).toBe('SIKOLA, NEOSIA, dan SIPAKAMASE terhubung');
  });
});

describe('help', () => {
  const ids = (l: 'id' | 'en') => helpWords(l).groups.flatMap((g) => g.entries.map((e) => e.id));
  it('has the same questions in both languages, each once', () => {
    expect(ids('en')).toEqual(ids('id'));
    expect(new Set(ids('id')).size).toBe(ids('id').length);
    for (const id of TOP_QUESTIONS) expect(ids('id')).toContain(id);
  });
  it('still answers every link of 1.2.0', () => {
    for (const { id } of FAQ) expect(ids('id'), id).toContain(helpId(id));
  });
  it('finds a question when every word is in it or its answer', () => {
    const find = (q: string) => findHelp(helpWords('id').groups, q).flatMap((g) => g.entries.map((e) => e.id));
    expect(find('')).toEqual(ids('id'));
    expect(find('  PASSWORD resmi ')).toContain('password');
    expect(find('password zebra')).toEqual([]);
  });
  it('is short and plain', () => {
    for (const l of ['id', 'en'] as const)
      for (const e of helpWords(l).groups.flatMap((g) => g.entries)) {
        expect(e.a.length, e.id).toBeLessThanOrEqual(210);
        expect(`${e.q} ${e.a}`, e.id).not.toMatch(/berkas|sinkron|\bsync\b|request|sesskey|Sipakamase|—/);
      }
  });
});

describe('the ask for feedback', () => {
  it('waits for a class, one within the hour, and a near deadline', () => {
    expect(goodMomentToAsk('rest', [], NOW)).toBe(true);
    expect(goodMomentToAsk('class', [], NOW)).toBe(false);
    expect(goodMomentToAsk('soon', [], NOW)).toBe(false);
    expect(goodMomentToAsk('rest', [NOW + 3600], NOW)).toBe(false);
    expect(goodMomentToAsk('rest', [NOW - 3600, null, NOW + 4 * 3600], NOW)).toBe(true);
  });
});

it('no video of 1.2.0 is packed any more', () => {
  expect(readFileSync('package.json', 'utf8')).not.toContain('guide:shots');
});
