import { describe, expect, it } from 'vitest';
import { BUDGET_KEY } from '@sulo/core/moodle/budget';
import type { MoodleClient, PageOutcome } from '@sulo/core/moodle/client';
import { SESSION_KEY } from '@sulo/core/moodle/session';
import { CURRENT_USER_KEY, userKey } from '@sulo/core/storage';
import { reserveRequest } from '@sulo/core/moodle/budget';
import { COURSE_SWEEP_FRESH_SEC, COURSE_SYNC_FRESH_SEC, gradeSweep, reportDue, SWEEP_GAP_SEC, SWEEP_OPEN, SWEEP_SYNC } from '@sulo/core/tasks/grade-sweep';
import type { CourseId, CourseRecord } from '@sulo/core/types';
import { memoryStore } from './helpers';

const NOW = Date.UTC(2026, 10, 27, 4, 0) / 1000;
const course = (id: number, active = true): CourseRecord => ({
  id: id as CourseId, fullname: `C${id}`, shortname: `C${id}`, startdate: NOW - 90 * 86_400, enddate: NOW + 90 * 86_400,
  parsed: { name: `C${id}`, classLetter: null, program: null, code: null, matched: true },
  inProgress: active, past: false, activeScore: active ? 8 : 0, activeReasons: active ? ['inprogress'] : [], activePin: active ? null : false, alias: null, color: null,
});
const report = (cmid: number) =>
  `<div class="popover-region" data-userid="5"></div><table class="user-grade"><tr><th class="column-itemname"><a href="/mod/assign/view.php?id=${cmid}">T</a></th><td class="column-grade">80,00</td></tr></table>`;

const reportPath = (id: number) => `/grade/report/user/index.php?id=${id}`;

/** `answer`: what a page answers instead of its report (undefined: the report). */
function setup(courses: CourseRecord[], extra: Record<string, unknown> = {}, answer: (path: string) => PageOutcome | undefined = () => undefined) {
  const store = memoryStore({ [CURRENT_USER_KEY]: 5, [userKey(5, 'courses')]: courses, [userKey(5, 'tasks')]: [], [SESSION_KEY]: { state: 'OK', userId: 5, checkedAt: NOW }, ...extra });
  const paths: string[] = [];
  const client: MoodleClient = {
    callBatch: async () => ({ kind: 'network_error' }),
    fetchPage: async (path) => {
      paths.push(path);
      return answer(path) ?? { kind: 'ok', html: report(Number(path.split('=')[1]) * 10) };
    },
  };
  let now = NOW;
  const deps = { client, store, clock: { now: () => now, localDate: () => '2026-11-27', localHour: () => 12 } };
  return { store, paths, deps, later: (s: number) => void (now += s) };
}

describe('grades without a tap: opening Tugas, and each sync', () => {
  it('opening Tugas reads every followed course, then nothing more for 10 minutes', async () => {
    const { paths, deps, store, later } = setup([course(1), course(2), course(3), course(9, false)]);
    expect(await gradeSweep(deps, SWEEP_OPEN)).toEqual({ read: 3, markedDone: 1 * 3 });
    expect(paths).toEqual(['/grade/report/user/index.php?id=1', '/grade/report/user/index.php?id=2', '/grade/report/user/index.php?id=3']);
    // Graded assignments never seen in the calendar joined the history.
    expect(((await store.get(userKey(5, 'tasks'))) as unknown[]).length).toBe(3);
    later(SWEEP_GAP_SEC - 1);
    expect(await gradeSweep(deps, SWEEP_OPEN)).toEqual({ read: 0, markedDone: 0 });
    // After the gap, a course is read again only after its hour.
    later(2);
    expect(await gradeSweep(deps, SWEEP_OPEN)).toEqual({ read: 0, markedDone: 0 });
    later(COURSE_SWEEP_FRESH_SEC);
    expect(await gradeSweep(deps, SWEEP_OPEN)).toEqual({ read: 3, markedDone: 0 });
    expect(paths).toHaveLength(6);
  });
  it('reads every due course at once, outside the loop guard: never the 30-minute pause, never one by one', async () => {
    const courses = Array.from({ length: 12 }, (_, i) => course(i + 1));
    // The window already holds 9 requests: a sweep still reads all 12, and leaves the window as it was.
    const recent = Array.from({ length: 9 }, () => NOW - 30);
    const { paths, deps, store } = setup(courses, { [BUDGET_KEY]: { date: '2026-11-27', used: 9, recent } });
    expect((await gradeSweep(deps, SWEEP_OPEN)).read).toBe(12);
    expect(paths).toHaveLength(12);
    const budget = (await store.get(BUDGET_KEY)) as { recent: number[]; pausedUntil?: number };
    expect(budget.recent).toHaveLength(9);
    expect(budget.pausedUntil).toBeUndefined();
  });
  it('grade pages stay outside the loop guard; every other request still counts', async () => {
    const store = memoryStore({ [BUDGET_KEY]: { date: '2026-11-27', used: 0, recent: Array.from({ length: 10 }, () => NOW - 10) } });
    const clock = { now: () => NOW, localDate: () => '2026-11-27', localHour: () => 12 };
    expect(await reserveRequest(store, clock, 150, 'assign')).toBe(true);
    expect(await reserveRequest(store, clock, 150, 'manual')).toBe(false);
  });
  it('a sync reads a course again after 6 hours; opening Tugas after 1', async () => {
    const { paths, deps, later } = setup([course(1)]);
    await gradeSweep(deps, SWEEP_SYNC);
    later(COURSE_SWEEP_FRESH_SEC + SWEEP_GAP_SEC);
    expect((await gradeSweep(deps, SWEEP_SYNC)).read).toBe(0);
    later(COURSE_SYNC_FRESH_SEC);
    expect((await gradeSweep(deps, SWEEP_SYNC)).read).toBe(1);
    expect(paths).toHaveLength(2);
  });
  it('keeps the day\'s last requests for syncs, and never runs with an ended session', async () => {
    const low = setup([course(1)], { [BUDGET_KEY]: { date: '2026-11-27', used: 135 } });
    expect(await gradeSweep(low.deps, SWEEP_OPEN)).toEqual({ read: 0, markedDone: 0 });
    const ended = setup([course(1)], { [SESSION_KEY]: { state: 'EXPIRED', userId: 5, checkedAt: NOW } });
    expect(await gradeSweep(ended.deps, SWEEP_OPEN)).toEqual({ read: 0, markedDone: 0 });
    expect([...low.paths, ...ended.paths]).toHaveLength(0);
  });
  it('a refusal stops it; a report Sulo cannot read is skipped from then on', () => {
    expect(reportDue(undefined, NOW)).toBe(true);
    expect(reportDue({ fetchedAt: null, requestAt: NOW, unreadable: true }, NOW + 99_999)).toBe(false);
    expect(reportDue({ fetchedAt: null, requestAt: NOW - 60, }, NOW)).toBe(false);
    expect(reportDue({ fetchedAt: NOW - COURSE_SWEEP_FRESH_SEC, requestAt: NOW - COURSE_SWEEP_FRESH_SEC }, NOW)).toBe(true);
  });
  it('a course whose report answers with an HTTP error does not stop the others', async () => {
    const { paths, deps } = setup([course(1), course(2), course(3)], {}, (path) => (path === reportPath(1) ? { kind: 'http_error', status: 403 } : undefined));
    expect((await gradeSweep(deps, SWEEP_OPEN)).read).toBe(2);
    expect(paths).toEqual([reportPath(1), reportPath(2), reportPath(3)]);
  });
  it('the course that failed is tried last in the next sweep, not first', async () => {
    const { paths, deps, later } = setup([course(1), course(2), course(3)], {}, (path) => (path === reportPath(1) ? { kind: 'http_error', status: 500 } : undefined));
    await gradeSweep(deps, SWEEP_OPEN);
    later(COURSE_SWEEP_FRESH_SEC + SWEEP_GAP_SEC);
    expect((await gradeSweep(deps, SWEEP_OPEN)).read).toBe(2);
    expect(paths.slice(3)).toEqual([reportPath(2), reportPath(3), reportPath(1)]);
  });
  it('a course read fine before that fails now goes last too; one never tried goes first', async () => {
    let failing = false;
    const { paths, deps, later, store } = setup([course(1), course(2), course(3)], {}, (path) => (failing && path === reportPath(1) ? { kind: 'http_error', status: 502 } : undefined));
    await gradeSweep(deps, SWEEP_OPEN);
    failing = true;
    later(COURSE_SWEEP_FRESH_SEC + SWEEP_GAP_SEC);
    await gradeSweep(deps, SWEEP_OPEN);
    // Its last good read is kept: only the order changes.
    expect(((await store.get(userKey(5, 'gradeReads'))) as Record<string, { fetchedAt: number | null }>)['1']?.fetchedAt).toBe(NOW);
    await store.set(userKey(5, 'courses'), [course(1), course(2), course(3), course(4)]);
    later(COURSE_SWEEP_FRESH_SEC + SWEEP_GAP_SEC);
    await gradeSweep(deps, SWEEP_OPEN);
    expect(paths.slice(6)).toEqual([reportPath(4), reportPath(2), reportPath(3), reportPath(1)]);
  });
  it('no connection stops the sweep at once: the courses after it are not asked', async () => {
    for (const kind of ['network_error', 'timeout'] as const) {
      const { paths, deps } = setup([course(1), course(2), course(3)], {}, (path) => (path === reportPath(2) ? { kind } : undefined));
      expect((await gradeSweep(deps, SWEEP_OPEN)).read).toBe(1);
      expect(paths).toEqual([reportPath(1), reportPath(2)]);
    }
  });
  it('a refusal by the client stops the sweep; so does an ended session', async () => {
    const refused = setup([course(1), course(2), course(3)], {}, () => ({ kind: 'refused', reason: 'BACKING_OFF' }));
    expect((await gradeSweep(refused.deps, SWEEP_OPEN)).read).toBe(0);
    expect(refused.paths).toEqual([reportPath(1)]);
    const ended = setup([course(1), course(2), course(3)], {}, () => ({ kind: 'login_required' }));
    expect((await gradeSweep(ended.deps, SWEEP_OPEN)).read).toBe(0);
    expect(ended.paths).toEqual([reportPath(1)]);
  });
});
