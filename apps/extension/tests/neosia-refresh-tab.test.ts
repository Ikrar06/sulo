import { describe, expect, it } from 'vitest';
import type { EndpointId } from '@sulo/core/neosia/allowlist';
import { leavePage, pageDone, REFRESH_TAB_KEY, startRefresh, type RefreshPages } from '@sulo/core/neosia/refresh-tab';
import type { Snapshots } from '@sulo/core/neosia/store';
import { NEOSIA_HOME, NEOSIA_KHS, NEOSIA_KRS } from '@sulo/core/links';
import { memoryStore } from './helpers';

const read = (at: number, ...endpoints: EndpointId[]) => Object.fromEntries(endpoints.map((e) => [e, { seenAt: at }])) as unknown as Snapshots;

describe('NEOSIA pages from one click (extension)', () => {
  const start = async (which: RefreshPages) => {
    const session = memoryStore();
    const opened: string[] = [];
    await startRefresh(session, which, async (url) => (opened.push(url), 7), 100);
    return { session, opened };
  };

  it('goes through the home page, the KHS and the KRS in one tab, then closes it', async () => {
    const { session, opened } = await start('all');
    expect(opened).toEqual([NEOSIA_HOME]);
    // Half a page is not a page, nor is what was read before, nor another tab.
    expect(await pageDone(session, 7, read(105, 'dashboard'), 105)).toBeNull();
    expect(await pageDone(session, 7, read(99, 'dashboard', 'belanja_krs'), 105)).toBeNull();
    expect(await pageDone(session, 8, read(105, 'dashboard', 'belanja_krs'), 105)).toBeNull();
    expect(await pageDone(session, 7, read(105, 'dashboard', 'belanja_krs'), 105)).toBe(0);
    expect(await leavePage(session, 7, 0, 108)).toEqual({ tabId: 7, at: 1, url: NEOSIA_KHS });
    // A timer left over from an earlier click changes nothing here.
    expect(await leavePage(session, 6, 1, 109)).toBeNull();
    // Asked twice (two answers close together), it moves on once.
    expect(await leavePage(session, 7, 0, 108)).toBeNull();
    expect(await pageDone(session, 7, read(110, 'getTranskripMahasiswa', 'mahasiswa/semester'), 110)).toBe(1);
    expect(await leavePage(session, 7, 1, 113)).toEqual({ tabId: 7, at: 2, url: NEOSIA_KRS });
    expect(await leavePage(session, 7, 2, 116)).toEqual({ tabId: 7, url: null });
    expect(session.dump()[REFRESH_TAB_KEY]).toBeUndefined();
  });

  it('waits for a sign-in on the first page, and passes over a later page without data', async () => {
    const { session } = await start('all');
    expect(await pageDone(session, 7, read(280, 'dashboard', 'belanja_krs'), 280)).toBe(0);
    await leavePage(session, 7, 0, 283);
    // Nothing came from the KHS: the caller leaves it after its wait.
    expect(await leavePage(session, 7, 1, 303)).toMatchObject({ url: NEOSIA_KRS });
  });

  it('lets go of a tab that stayed without data too long, and leaves it open', async () => {
    const one = await start('khs');
    expect(await pageDone(one.session, 7, read(131, 'getTranskripMahasiswa', 'mahasiswa/semester'), 131)).toBeNull();
    expect(one.session.dump()[REFRESH_TAB_KEY]).toBeUndefined();
    const all = await start('all');
    expect(await pageDone(all.session, 7, read(401, 'dashboard', 'belanja_krs'), 401)).toBeNull();
    expect(await leavePage(all.session, 7, 0, 402)).toBeNull();
  });

  it('tracks nothing when no tab could open', async () => {
    const session = memoryStore();
    expect(await startRefresh(session, 'all', async () => undefined, 100)).toBe(false);
    expect(session.dump()[REFRESH_TAB_KEY]).toBeUndefined();
  });
});

describe('the phone\'s scheduled NEOSIA visit', async () => {
  const { visitDue, busyPeriod } = await import('@sulo/core/neosia/visit');
  const k = (kategori: string, mulai: string, selesai: string) => ({ kategori, mulai, selesai }) as never;
  const cal = [k('krs', '2027-01-03', '2027-02-12'), k('nilai', '2026-12-21', '2026-12-27')];
  const base = { consented: true, configAllows: true, moduleOn: true, lastVisitAt: 0, now: 0, today: '2026-11-26', kegiatan: cal };
  const DAY = 86_400;

  it('never without consent, the config, or the module', () => {
    expect(visitDue({ ...base, consented: false, lastVisitAt: null })).toBe(false);
    expect(visitDue({ ...base, configAllows: false, lastVisitAt: null })).toBe(false);
    expect(visitDue({ ...base, moduleOn: false, lastVisitAt: null })).toBe(false);
    expect(visitDue({ ...base, lastVisitAt: null })).toBe(true);
  });

  it('daily in the KRS and grade periods, weekly otherwise', () => {
    expect(busyPeriod(cal, '2027-01-10')).toBe(true);
    expect(busyPeriod(cal, '2026-12-22')).toBe(true);
    expect(busyPeriod(cal, '2026-11-26')).toBe(false);
    expect(visitDue({ ...base, today: '2027-01-10', now: DAY })).toBe(true);
    expect(visitDue({ ...base, now: DAY })).toBe(false);
    expect(visitDue({ ...base, now: 7 * DAY })).toBe(true);
  });
});

describe('NEOSIA session log (debug builds)', async () => {
  const { neosiaSessionHours, noteNeosiaSession, NEOSIA_SESSION_LOG_KEY } = await import('@sulo/core/neosia/session-log');
  it('measures each session from its first sign-in seen to the next login page', async () => {
    const { memoryStore } = await import('./helpers');
    const store = memoryStore();
    for (const [at, event] of [[0, 'signed_in'], [3600, 'signed_in'], [5 * 3600, 'needs_login'], [6 * 3600, 'needs_login'], [7 * 3600, 'signed_in']] as const) await noteNeosiaSession(store, { at, event, via: 'tap' });
    expect(neosiaSessionHours(store.dump()[NEOSIA_SESSION_LOG_KEY] as never)).toEqual([5]);
  });
});
