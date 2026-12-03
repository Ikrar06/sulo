import { describe, expect, it } from 'vitest';
import { CYCLE_KEY, runNotifyCycle, type Notifier } from '@sulo/core/reminders/run';
import { SESSION_KEY } from '@sulo/core/moodle/session';
import { PREFS_KEY } from '@sulo/core/prefs';
import { CURRENT_USER_KEY, userKey } from '@sulo/core/storage';
import type { ChangeLogEntry, CourseRecord, Task } from '@sulo/core/types';
import { memoryStore } from './helpers';

const H = 3600;
const DAY = 86_400;
const NOW = Date.UTC(2026, 11, 2, 0, 8) / 1000; // Wed 2 Dec 2026, 08.08 WITA
const TZ = 'Asia/Makassar';

const course = (id: number): CourseRecord => ({
  id, fullname: `MK ${id}`, shortname: `MK${id}`, startdate: NOW - 90 * DAY, enddate: NOW + 90 * DAY,
  parsed: { name: `Mk ${id}`, classLetter: 'B', program: null, code: null, matched: true },
  inProgress: true, past: false, activeScore: 8, activeReasons: ['inprogress'], activePin: null, alias: null, color: null,
});
const task = (eventId: number, dueIn: number, extra: Partial<Task> = {}): Task => ({
  eventId, cmId: eventId * 10, courseId: 1, name: `Tugas ${eventId}`, module: 'assign', dueAt: NOW + dueIn, url: '',
  overdue: false, firstSeenAt: NOW - 10 * DAY, lastSeenAt: NOW, missingSince: null, ...extra,
});
const reminders = (stages: number[]) => ({
  enabled: true, stages, quiet: { enabled: true, startMin: 22 * 60, endMin: 6 * 60 }, lastStageDuringQuiet: true,
  morning: { enabled: false, atMin: 420 }, snoozeMorningMin: 420,
});

function setup(tasks: Task[], extra: Record<string, unknown> = {}) {
  return memoryStore({
    [CURRENT_USER_KEY]: 5,
    [userKey(5, 'tasks')]: tasks,
    [userKey(5, 'courses')]: [course(1)],
    [SESSION_KEY]: { state: 'OK', userId: 5, checkedAt: NOW },
    ...extra,
  });
}

function runner(store: ReturnType<typeof memoryStore>) {
  const shown: string[] = [];
  const notifier: Notifier = { show: async (id) => void shown.push(id) };
  const at = (now: number, more: { deliveredUntil?: number } = {}) => runNotifyCycle({ store, now, timeZone: TZ, uiLanguage: 'id', notifier, ...more });
  return { shown, at };
}

/** An account whose cycle has run before: sent keys exist and the last cycle is known. */
const settled = (lastCycleAt: number, keys: Record<string, number> = {}) => ({ [userKey(5, 'notified')]: { 'm:2026-12-01': lastCycleAt, ...keys, [CYCLE_KEY]: lastCycleAt } });

describe('a reminder that only just became possible is not a missed one', () => {
  it('a stage turned on after its time is recorded without a notification, and the later stage still comes', async () => {
    // Due in 5 hours, only "3 jam" chosen so far: nothing has fired.
    const store = setup([task(1, 5 * H)], { ...settled(NOW - 60), [PREFS_KEY]: { reminders: reminders([180]) } });
    const { shown, at } = runner(store);
    await at(NOW);
    expect(shown).toEqual([]);
    // The student adds "6 jam", whose time passed an hour ago.
    await store.set(PREFS_KEY, { reminders: reminders([360, 180]) });
    const r = await at(NOW + 30);
    expect(shown).toEqual([]);
    expect(r.nextAt).toBe(NOW + 2 * H);
    await at(NOW + 2 * H);
    expect(shown).toEqual([`task|1|t:1:180:${NOW + 5 * H}`]);
  });

  it('undoing "selesai" is silent', async () => {
    const store = setup([task(1, 2 * H)], { ...settled(NOW - 60), [userKey(5, 'taskState')]: { '1': { doneManually: true } } });
    const { shown, at } = runner(store);
    await at(NOW);
    await store.set(userKey(5, 'taskState'), {});
    await at(NOW + 30);
    await at(NOW + 90);
    expect(shown).toEqual([]);
  });

  it('following a course is silent', async () => {
    const store = setup([task(1, 2 * H, { courseId: 2 })], settled(NOW - 60));
    const { shown, at } = runner(store);
    await at(NOW);
    await store.set(userKey(5, 'courses'), [course(1), course(2)]);
    await at(NOW + 30);
    expect(shown).toEqual([]);
  });

  it('a task the student adds with a near deadline is silent, its later stage still comes', async () => {
    const store = setup([], { ...settled(NOW - 60), [PREFS_KEY]: { reminders: reminders([1440, 60]) } });
    const { shown, at } = runner(store);
    await at(NOW);
    await store.set(userKey(5, 'ownTasks'), [{ id: -179_617_008_000, title: 'Presentasi', courseId: 1, dueAt: NOW + 2 * H, createdAt: NOW + 20 }]);
    await at(NOW + 30);
    expect(shown).toEqual([]);
    await at(NOW + H);
    expect(shown).toHaveLength(1);
  });

  it('a first cycle of a new account records the passed stages silently', async () => {
    const store = setup([task(1, 2 * H, { firstSeenAt: NOW }), task(2, 30 * H, { firstSeenAt: NOW })]);
    const { shown, at } = runner(store);
    const r = await at(NOW);
    expect(shown).toEqual([]);
    // Task 2's "1 hari" stage is still ahead.
    expect(r.nextAt).toBe(NOW + 6 * H);
  });
});

describe('what is still notified', () => {
  it('a stage whose time passed while the browser was closed', async () => {
    const store = setup([task(1, 5 * H)], { ...settled(NOW - 60), [PREFS_KEY]: { reminders: reminders([180]) } });
    const { shown, at } = runner(store);
    await at(NOW);
    // Nothing ran between 08.08 and 11.00; the stage fell at 10.08.
    await at(NOW + 3 * H - 8 * 60);
    expect(shown).toEqual([`task|1|t:1:180:${NOW + 5 * H}`]);
  });

  it('a task a sync has just found, already inside a stage', async () => {
    const store = setup([], settled(NOW - 60));
    const { shown, at } = runner(store);
    await at(NOW);
    await store.set(userKey(5, 'tasks'), [task(1, 2 * H, { firstSeenAt: NOW + 20 })]);
    await at(NOW + 30);
    expect(shown).toEqual([`task|1|t:1:180:${NOW + 2 * H}`]);
  });

  it('a stage held by quiet hours, when they end', async () => {
    // 23.00 WITA; due at 09.00 tomorrow. "1 hari" passed at 09.00 today, the browser was closed all day.
    const night = Date.UTC(2026, 11, 2, 15, 0) / 1000;
    const due = Date.UTC(2026, 11, 3, 1, 0) / 1000;
    const store = setup([task(1, 0, { dueAt: due })], { ...settled(night - 20 * H), [PREFS_KEY]: { reminders: reminders([1440, 60]) } });
    const { shown, at } = runner(store);
    const r = await at(night);
    expect(shown).toEqual([]);
    const morning = Date.UTC(2026, 11, 2, 22, 0) / 1000; // 06.00 WITA
    expect(r.nextAt).toBe(morning);
    await at(morning);
    expect(shown).toEqual([`task|1|t:1:1440:${due}`]);
  });

  it('an account from before this rule (sent keys, no cycle time) behaves as before, once', async () => {
    const store = setup([task(1, 2 * H)], { [userKey(5, 'notified')]: { 'm:2026-12-01': NOW - DAY } });
    const { shown, at } = runner(store);
    await at(NOW);
    expect(shown).toHaveLength(1);
  });

  it('a snoozed reminder at its time', async () => {
    const store = setup([task(1, 5 * H)], { ...settled(NOW - 60, { [`t:1:4320:${NOW + 5 * H}`]: NOW - DAY, [`t:1:1440:${NOW + 5 * H}`]: NOW - DAY }), [userKey(5, 'taskState')]: { '1': { snoozedUntil: NOW + H } } });
    const { shown, at } = runner(store);
    await at(NOW);
    await at(NOW + H);
    expect(shown).toEqual([`task|1|t:1:snooze:${NOW + H}`]);
  });
});

describe('the phone: what the system already delivered is not shown again', () => {
  it('a stage inside the time the last plan covered is silent; one beyond it is shown', async () => {
    const store = setup([task(1, 5 * H)], { ...settled(NOW - 60), [PREFS_KEY]: { reminders: reminders([180, 60]) } });
    const { shown, at } = runner(store);
    // The app comes back at 10.30: "3 jam" fell at 10.08, and the phone's own scheduled notification showed it.
    await at(NOW + 2 * H + 22 * 60, { deliveredUntil: NOW + 7 * DAY });
    expect(shown).toEqual([]);
    // "1 jam" falls at 12.08, after the plan's cover ended at 11.00: it was never scheduled.
    await at(NOW + 4 * H + 5 * 60, { deliveredUntil: NOW + 3 * H - 8 * 60 });
    expect(shown).toEqual([`task|1|t:1:60:${NOW + 5 * H}`]);
  });
});

describe('sent keys live as long as what they belong to', () => {
  const entry = (at: number): ChangeLogEntry => ({ id: 'task:9:due:123', at, notify: true, seen: true, opens: 0, change: { kind: 'due_changed', eventId: 9, cmId: 90, courseId: 1, name: 'Tugas 9', from: 100, to: 123 } } as ChangeLogEntry);

  it('news still in the log does not notify again after 30 days', async () => {
    const store = setup([], { [userKey(5, 'changes')]: [entry(NOW)], [userKey(5, 'notified')]: { 'm:2026-12-01': NOW - DAY } });
    const { shown, at } = runner(store);
    for (const day of [0, 1, 29, 30, 31, 32, 61, 62, 93]) await at(NOW + day * DAY + 60);
    expect(shown.filter((id) => id.startsWith('changes'))).toEqual(['changes|task:9:due:123']);
  });

  it('news older than a week is recorded without a notification', async () => {
    const store = setup([], { [userKey(5, 'changes')]: [entry(NOW - 8 * DAY)], ...settled(NOW - 9 * DAY) });
    const { shown, at } = runner(store);
    await at(NOW);
    await at(NOW + 60);
    expect(shown).toEqual([]);
  });

  it('the sign-in notice does not come back 30 days into the same ended session', async () => {
    const expiredAt = NOW - 2 * DAY;
    const store = setup([], { [SESSION_KEY]: { state: 'EXPIRED', userId: 5, checkedAt: NOW, expiredAt }, [userKey(5, 'sync')]: { lastSyncAt: NOW - 3 * DAY }, [userKey(5, 'notified')]: { 'm:2026-12-01': NOW - DAY } });
    const { shown, at } = runner(store);
    for (const day of [0, 1, 2, 31, 32, 33, 62]) await at(NOW + day * DAY + 3 * H);
    expect(shown.filter((id) => id.startsWith('session'))).toHaveLength(2);
  });
});
