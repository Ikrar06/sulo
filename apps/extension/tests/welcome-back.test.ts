import { describe, expect, it } from 'vitest';
import { welcomeWords } from '@sulo/core/i18n/ext2-welcome';
import type { Change } from '@sulo/core/types';
import type { Banner } from '@sulo/core/view/popup-view';
import { BACK_KEY, forgetBack, noteReturn, readBack, welcomeState, type WelcomeFacts } from '@sulo/core/view/welcome-back';
import { LAST_OPEN_KEY } from '@sulo/core/watch/idle';
import { memoryStore } from './helpers';

const DAY = 86_400;
const USER = { courses: [{ id: 7, fullname: 'Statistika', shortname: 'Statistika', parsed: { name: 'Statistika' }, activePin: true, activeScore: 0, alias: null, color: null }], tasks: [], changes: [], taskState: {}, taskGrades: {} };
const now = 1_790_000_000;
const since = now - 17 * DAY;
const change = (c: object, at = now - DAY, seen = false) => ({ id: `${JSON.stringify(c)}${at}`, at, change: c as Change, seen, notify: true, opens: 0 });
const added = (eventId: number, dueAt: number | null) => ({ kind: 'task_added', courseId: 7, eventId, cmId: 100 + eventId, name: 'Kuis', dueAt, url: '' });
const task = (eventId: number, dueAt: number | null, more: object = {}) => ({ eventId, cmId: 100 + eventId, courseId: 7, name: 'Kuis', dueAt, module: 'assign', missingSince: null, pastWindow: false, url: '', ...more });
const state = (user: object = {}, more: Partial<WelcomeFacts> = {}) => welcomeState({ back: { since, at: now }, user: { ...USER, ...user } as unknown as WelcomeFacts['user'], banner: null, syncing: false, lastSyncAt: now, now, tried: false, ...more });

describe('a return after a break', () => {
  it('is noted from two weeks on, kept until greeted, and for one day', async () => {
    const store = memoryStore({ [LAST_OPEN_KEY]: now - 14 * DAY + 1 });
    await noteReturn(store, now);
    expect(await readBack(store, now)).toBeNull();
    await noteReturn(store, now + 14 * DAY);
    const back = { since: now, at: now + 14 * DAY };
    expect(await readBack(store, back.at)).toEqual(back);
    // Opened again before it was greeted.
    await noteReturn(store, back.at + 60);
    expect(await readBack(store, back.at + 60)).toEqual(back);
    expect(await readBack(store, back.at + DAY)).toBeNull();
    await forgetBack(store);
    expect(await store.get(BACK_KEY)).toBeUndefined();
  });
  it('never on the first opening, and never from a broken value', async () => {
    const store = memoryStore({});
    await noteReturn(store, now);
    expect(await readBack(store, now)).toBeNull();
    await store.set(BACK_KEY, 'x');
    expect(await readBack(store, now)).toBeNull();
  });
});

describe('what it says', () => {
  const old = { lastSyncAt: now - 10 * DAY };
  it('offers to refresh what is from before the return, and sends nothing by itself', () => {
    expect(state({}, old)).toEqual({ kind: 'stopped', since: old.lastSyncAt, act: 'refresh' });
    expect(state({}, { ...old, syncing: true })).toEqual({ kind: 'reading' });
    expect(state({}, { ...old, tried: true })).toMatchObject({ kind: 'unreachable' });
    expect(state({}, { ...old, banner: { kind: 'offline' } })).toMatchObject({ kind: 'unreachable' });
  });
  it('asks to sign in, and leaves other troubles to their own line', () => {
    expect(state({}, { ...old, banner: { kind: 'session_expired', lastSyncAt: null } })).toMatchObject({ kind: 'signIn' });
    for (const kind of ['disabled_remotely', 'parser_broken', 'sikola_action', 'limit']) expect(state({}, { ...old, banner: { kind } as Banner })).toBeNull();
    expect(state({}, { lastSyncAt: null })).toBeNull();
  });
  it('counts what came since the last opening, each task once', () => {
    const user = {
      tasks: [task(1, now + DAY), task(2, now - DAY), task(3, since - DAY)],
      changes: [
        change(added(1, now + DAY)),
        change({ kind: 'added', courseId: 7, cmId: 101, module: 'assign', name: 'Kuis', url: null, since: 0 }),
        change(added(2, now - DAY)),
        change({ kind: 'neosia_grade', courseId: null, key: 'k', name: 'Statistika' }),
        change({ kind: 'forum', courseId: 7, notification: { subject: 'x', contexturl: null } }),
        change({ kind: 'forum', courseId: 7, notification: { subject: 'y', contexturl: null } }, now, true),
        change({ kind: 'forum', courseId: 7, notification: { subject: 'z', contexturl: null } }, since - 1),
      ],
    };
    expect(state(user)).toEqual({ kind: 'found', tasks: 1, grades: 1, all: 3, late: 1, act: 'news' });
    expect(state({ ...user, changes: [] })).toMatchObject({ all: 0, late: 1, act: 'tasks' });
    expect(state()).toMatchObject({ all: 0, late: 0, act: 'start' });
  });
  it('reads well in both languages', () => {
    const [id, en] = [welcomeWords('id'), welcomeWords('en')];
    expect([id.fresh(2, 1, 3), id.fresh(0, 0, 4), id.late(1)]).toEqual(['2 tugas dan 1 nilai baru', '4 kabar baru', '1 tugas terlambat']);
    expect([en.fresh(1, 2, 3), en.fresh(0, 0, 1), en.late(2)]).toEqual(['1 new task and 2 new grades', '1 new update', '2 overdue tasks']);
  });
});
