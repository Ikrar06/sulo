import { describe, expect, it, vi } from 'vitest';
import type { Clock, KeyValueStore } from '@sulo/core/types';

vi.mock('@capacitor/preferences', () => ({ Preferences: {} }));
vi.mock('@capacitor/local-notifications', () => ({ LocalNotifications: {} }));
vi.mock('../src/session', () => ({ SuloSession: {} }));

const { loadDashboardData } = await import('@sulo/core/view/dashboard-data');
const { SYNC_LOCK_KEY } = await import('@sulo/core/sync/lock');
const { tickData, isDataChange, reloadDelay, RELOAD_MIN_GAP_MS, RELOAD_SETTLE_MS } = await import('../src/shell/data');

const ZONE = 'Asia/Makassar';
// 2 Dec 2026 10:00 WITA.
const T0 = Date.UTC(2026, 11, 2, 2, 0, 0) / 1000;

function memoryStore(seed: Record<string, unknown> = {}): KeyValueStore {
  const map = new Map<string, unknown>(Object.entries(seed));
  return {
    get: async <T,>(key: string) => map.get(key) as T | undefined,
    set: async (key, value) => void map.set(key, value),
    remove: async (keys) => void (Array.isArray(keys) ? keys : [keys]).forEach((k) => map.delete(k)),
    keys: async (prefix) => [...map.keys()].filter((k) => k.startsWith(prefix)),
  };
}
const clockAt = (now: number): Clock => ({ now: () => now, localDate: () => new Date((now + 8 * 3600) * 1000).toISOString().slice(0, 10), localHour: () => 10 });

describe('the minute tick moves only the time', () => {
  it('gives what a fresh read a minute later gives, without reading storage', async () => {
    const store = memoryStore();
    const before = await loadDashboardData(store, clockAt(T0), ZONE, true);
    const ticked = tickData(before, T0 + 60, ZONE, true);
    expect(ticked).toEqual(await loadDashboardData(store, clockAt(T0 + 60), ZONE, true));
  });
  it('keeps every other field by reference', async () => {
    const before = await loadDashboardData(memoryStore(), clockAt(T0), ZONE, true);
    const ticked = tickData(before, T0 + 60, ZONE, true)!;
    expect(ticked.now).toBe(T0 + 60);
    expect(ticked.input.now).toBe(T0 + 60);
    for (const key of ['user', 'prefs', 'pending', 'calendar', 'neosia', 'sipakamase', 'today', 'userId'] as const) expect(ticked[key]).toBe(before[key]);
    for (const key of ['user', 'syncStatus', 'remoteConfig', 'budget'] as const) expect(ticked.input[key]).toBe(before.input[key]);
    // The data it came from is not touched.
    expect(before.now).toBe(T0);
    expect(before.input.now).toBe(T0);
  });
  it('the same second changes nothing', async () => {
    const before = await loadDashboardData(memoryStore(), clockAt(T0), ZONE, true);
    expect(tickData(before, T0, ZONE, true)).toBe(before);
  });
  it('going offline shows in the view', async () => {
    const before = await loadDashboardData(memoryStore(), clockAt(T0), ZONE, true);
    expect(tickData(before, T0 + 60, ZONE, false)).toEqual(await loadDashboardData(memoryStore(), clockAt(T0 + 60), ZONE, false));
  });
  it('a new local day asks for a full read (the budget starts over)', async () => {
    const before = await loadDashboardData(memoryStore(), clockAt(T0), ZONE, true);
    expect(tickData(before, T0 + 13 * 3600 + 59 * 60, ZONE, true)).not.toBeNull();
    expect(tickData(before, T0 + 14 * 3600, ZONE, true)).toBeNull();
  });
  it('a sync lock in force asks for a full read (it may have run out)', async () => {
    const store = memoryStore({ [SYNC_LOCK_KEY]: { cycleId: 'a', expiresAt: T0 + 30 } });
    const before = await loadDashboardData(store, clockAt(T0), ZONE, true);
    expect(before.input.syncing).toBe(true);
    expect(tickData(before, T0 + 60, ZONE, true)).toBeNull();
  });
});

describe('which storage changes reload the screen and plan reminders again', () => {
  it('data does; the plan\'s own writes do not, or every plan would start the next one', () => {
    for (const key of ['u:7:tasks', 'u:7:taskState', 'u:7:presensi', 'global:prefs', 'global:remoteConfig']) expect(isDataChange(key)).toBe(true);
    for (const key of ['mobile:scheduledReminders', 'u:7:notified', 'global:notifyLog']) expect(isDataChange(key)).toBe(false);
  });

  it('a burst settles briefly, and reloads keep a gap while a sync writes for seconds', () => {
    expect(reloadDelay(10_000, 0)).toBe(RELOAD_SETTLE_MS);
    expect(reloadDelay(10_000, 9_900)).toBe(RELOAD_MIN_GAP_MS - 100);
    expect(reloadDelay(10_000, 9_400)).toBe(RELOAD_SETTLE_MS);
  });
});
