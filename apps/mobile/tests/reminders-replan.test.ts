// Planning again must not show a reminder twice (1.2.0). The phone never runs code at a reminder's time:
// the system shows what the last plan scheduled. A later plan then finds that stage "due and not sent";
// it must know the system already showed it (core reminders/plan.ts, deliveredUntil).
import { beforeEach, describe, expect, it, vi } from 'vitest';

const prefs = new Map<string, string>();
vi.mock('@capacitor/preferences', () => ({
  Preferences: {
    get: async ({ key }: { key: string }) => ({ value: prefs.get(key) ?? null }),
    set: async ({ key, value }: { key: string; value: string }) => void prefs.set(key, value),
    remove: async ({ key }: { key: string }) => void prefs.delete(key),
    keys: async () => ({ keys: [...prefs.keys()] }),
  },
}));
vi.mock('@capacitor/local-notifications', () => ({ LocalNotifications: { checkPermissions: async () => ({ display: 'granted' }), schedule: async () => undefined, cancel: async () => undefined, getPending: async () => ({ notifications: [] }), createChannel: async () => undefined, deleteChannel: async () => undefined, listChannels: async () => ({ channels: [] }), addListener: async () => ({ remove: async () => undefined }) } }));

const { createMobilePlatform } = await import('../src/platform');
const { planReminders, scheduleReminders, HORIZON_DAYS } = await import('../src/reminders');
const { COVERED_KEY, CYCLE_KEY } = await import('@sulo/core/reminders/run');
const { readUser, switchUser, writeUser } = await import('@sulo/core/storage');
const { zonedToUnix } = await import('@sulo/core/reminders/zoned');
const { DEFAULT_REMINDERS } = await import('@sulo/core/reminders/settings');
const { DEFAULT_PREFS } = await import('@sulo/core/prefs');

const TZ = 'Asia/Makassar';
const H = 3600;
const DAY = 86_400;
const NOW = zonedToUnix('2026-12-02', 8 * 60, TZ);

const task = (eventId: number, dueAt: number, firstSeenAt: number) => ({ eventId, cmId: eventId, courseId: 5, name: `Laporan ${eventId}`, module: 'assign', dueAt, url: '', overdue: false, firstSeenAt, lastSeenAt: firstSeenAt, missingSince: null });

async function phone() {
  prefs.clear();
  const platform = createMobilePlatform();
  await switchUser(platform.store, 7);
  await writeUser(platform.store, 7, 'sync', { lastSyncAt: NOW, lastCourseListAt: NOW });
  await writeUser(platform.store, 7, 'courses', [{ id: 5, fullname: 'HIDROLOGI A [D001]', shortname: 'H', startdate: NOW - 30 * DAY, enddate: 0, parsed: { name: 'Hidrologi', classLabel: 'A', code: 'D001' }, inProgress: true, past: false, activeScore: 0, activeReasons: [], activePin: true, alias: null, color: null }] as never);
  // Due at 13.00: "3 hari" and "1 hari" have passed, "3 jam" falls at 10.00.
  await writeUser(platform.store, 7, 'tasks', [task(1, NOW + 5 * H, NOW - 10 * DAY)] as never);
  await platform.store.set('global:prefs', { ...DEFAULT_PREFS, reminders: { ...DEFAULT_REMINDERS, enabled: true } });
  return platform;
}
const tasksOf = (planned: { id: string; at: number }[]) => planned.filter((p) => p.id.startsWith('task|') || p.id.startsWith('summary|')).map((p) => ({ id: p.id, at: p.at }));

describe('planning again on the phone', () => {
  beforeEach(() => prefs.clear());

  it('a first plan schedules the stage ahead and nothing "due now"', async () => {
    const platform = await phone();
    expect(tasksOf(await planReminders(platform.store, NOW, TZ, 'id'))).toEqual([{ id: `task|1|t:1:180:${NOW + 5 * H}`, at: NOW + 2 * H }]);
  });

  it('after the stage\'s time, a new plan does not show it again', async () => {
    const platform = await phone();
    await writeUser(platform.store, 7, 'notified', { [CYCLE_KEY]: NOW, [COVERED_KEY]: NOW + HORIZON_DAYS * DAY });
    // 10.30: the system showed "3 jam" at 10.00 from the plan made at 08.00.
    expect(tasksOf(await planReminders(platform.store, NOW + 2 * H + 30 * 60, TZ, 'id'))).toEqual([]);
  });

  it('a task a sync has just found, already inside a stage, is still shown at once', async () => {
    const platform = await phone();
    await writeUser(platform.store, 7, 'notified', { [CYCLE_KEY]: NOW, [COVERED_KEY]: NOW + HORIZON_DAYS * DAY });
    const later = NOW + H;
    await writeUser(platform.store, 7, 'tasks', [task(1, NOW + 5 * H, NOW - 10 * DAY), task(2, later + 2 * H, later - 10)] as never);
    const planned = tasksOf(await planReminders(platform.store, later, TZ, 'id'));
    expect(planned[0]).toEqual({ id: `task|2|t:2:180:${later + 2 * H}`, at: later });
  });

  it('a stage after the reach of the last plan (the app stayed closed for more than a week) is shown', async () => {
    const platform = await phone();
    const due = NOW + 9 * DAY;
    await writeUser(platform.store, 7, 'tasks', [task(1, due, NOW - 10 * DAY)] as never);
    await writeUser(platform.store, 7, 'notified', { [CYCLE_KEY]: NOW, [COVERED_KEY]: NOW + HORIZON_DAYS * DAY });
    // Opened 8 days and 1 hour later: "1 hari" fell an hour ago, beyond what was scheduled.
    const opened = NOW + 8 * DAY + H;
    expect(tasksOf(await planReminders(platform.store, opened, TZ, 'id'))[0]).toEqual({ id: `task|1|t:1:1440:${due}`, at: opened });
  });

  it('scheduling remembers the plan: when it was made and how far it reaches', async () => {
    const platform = await phone();
    await scheduleReminders(platform);
    const notified = await readUser(platform.store, 7, 'notified');
    expect(notified[COVERED_KEY]! - notified[CYCLE_KEY]!).toBe(HORIZON_DAYS * DAY);
  });
});
